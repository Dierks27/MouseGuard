package io.github.dierks27.mouseguard.watch;

import io.github.dierks27.mouseguard.MouseGuard;
import org.lwjgl.sdl.SDLProperties;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.APIUtil;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.lwjgl.system.SharedLibrary;

/**
 * The few Windows functions we need, all from user32.dll and documented by Microsoft. None of them activates a window,
 * moves the cursor or waits for another program. On other systems every answer is "unknown" and nothing is done.
 */
final class WindowsDesktop implements Desktop {
	private static final int WM_NULL = 0;
	private static final int RECT_BYTES = 16;

	private final long disableGhosting;
	private final long isHung;
	private final long postMessage;
	private final long getForegroundWindow;
	private final long isIconic;
	private final long isVisible;
	private final long findWindow;
	private final long getRect;

	private volatile long hwnd;

	private WindowsDesktop(SharedLibrary user32) {
		disableGhosting = APIUtil.apiGetFunctionAddressOptional(user32, "DisableProcessWindowsGhosting");
		isHung = APIUtil.apiGetFunctionAddressOptional(user32, "IsHungAppWindow");
		postMessage = APIUtil.apiGetFunctionAddressOptional(user32, "PostMessageW");
		getForegroundWindow = APIUtil.apiGetFunctionAddressOptional(user32, "GetForegroundWindow");
		isIconic = APIUtil.apiGetFunctionAddressOptional(user32, "IsIconic");
		isVisible = APIUtil.apiGetFunctionAddressOptional(user32, "IsWindowVisible");
		findWindow = APIUtil.apiGetFunctionAddressOptional(user32, "FindWindowExW");
		getRect = APIUtil.apiGetFunctionAddressOptional(user32, "GetWindowRect");
	}

	/** {@code null} on anything but Windows, or if user32 can't be used. */
	static WindowsDesktop open() {
		if (Platform.get() != Platform.WINDOWS) {
			return null;
		}
		try {
			return new WindowsDesktop(APIUtil.apiCreateLibrary("user32"));
		} catch (Throwable t) {
			MouseGuard.LOGGER.warn("Windows functions are not available: {}", t.toString());
			return null;
		}
	}

	/** Render thread: ask SDL for the Windows handle of the game's window. */
	static long findHandle(long sdlWindow) {
		if (Platform.get() != Platform.WINDOWS) {
			return 0;
		}
		return SDLProperties.SDL_GetPointerProperty(
				SDLVideo.SDL_GetWindowProperties(sdlWindow), SDLVideo.SDL_PROP_WINDOW_WIN32_HWND_POINTER, 0L);
	}

	@Override
	public void setWindow(long hwnd) {
		this.hwnd = hwnd;
	}

	/** Handles are 32-bit numbers stretched to 64 bits, so a valid one may be negative; only 0 means "none". */
	@Override
	public boolean hasWindow() {
		return hwnd != 0;
	}

	/** Lasts until the game closes and concerns only this game. */
	boolean disableGhosting() {
		if (disableGhosting == 0) {
			return false;
		}
		JNI.callV(disableGhosting);
		return true;
	}

	/** Whether Windows holds our window for "not responding". */
	@Override
	public Boolean isNotResponding() {
		return ask(isHung);
	}

	@Override
	public Boolean isMinimised() {
		return ask(isIconic);
	}

	@Override
	public Boolean isVisible() {
		return ask(isVisible);
	}

	@Override
	public Boolean isInFront() {
		return hwnd == 0 || getForegroundWindow == 0 ? null : JNI.callP(getForegroundWindow) == hwnd;
	}

	private Boolean ask(long function) {
		long window = hwnd;
		return window == 0 || function == 0 ? null : JNI.callPI(window, function) != 0;
	}

	/**
	 * Puts an empty message (WM_NULL, "does nothing") into our own window's queue and returns at once. The game's next
	 * look for events fetches it, which shows Windows that the window answers. No focus, no cursor, no input.
	 */
	@Override
	public boolean nudge() {
		long window = hwnd;
		return window != 0 && postMessage != 0 && JNI.callPPPI(window, WM_NULL, 0L, 0L, postMessage) != 0;
	}

	/** Whether a Windows "ghost window" (the still copy laid over a program that doesn't answer) lies over our window. */
	@Override
	public Boolean isCoveredByGhost() {
		long window = hwnd;
		if (window == 0 || findWindow == 0 || getRect == 0) {
			return null;
		}
		try (MemoryStack stack = MemoryStack.stackPush()) {
			long className = MemoryUtil.memAddress(stack.UTF16("Ghost"));
			long ours = stack.nmalloc(4, RECT_BYTES);
			long other = stack.nmalloc(4, RECT_BYTES);
			if (JNI.callPPI(window, ours, getRect) == 0) {
				return null;
			}
			long ghost = 0;
			for (int i = 0; i < 20; i++) {
				ghost = JNI.callPPPPP(0L, ghost, className, 0L, findWindow);
				if (ghost == 0) {
					return false;
				}
				if (JNI.callPPI(ghost, other, getRect) != 0 && overlap(ours, other)) {
					return true;
				}
			}
			return false;
		}
	}

	private static boolean overlap(long a, long b) {
		// RECT: left, top, right, bottom
		return MemoryUtil.memGetInt(a) < MemoryUtil.memGetInt(b + 8)
				&& MemoryUtil.memGetInt(b) < MemoryUtil.memGetInt(a + 8)
				&& MemoryUtil.memGetInt(a + 4) < MemoryUtil.memGetInt(b + 12)
				&& MemoryUtil.memGetInt(b + 4) < MemoryUtil.memGetInt(a + 12);
	}
}
