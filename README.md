# Mouse Guard

A tiny client-side Fabric mod for Minecraft **26.3**, for running two Minecraft windows on one PC.

**What it does:** while this game's window does **not** have focus, the game never moves or captures the real mouse cursor and ignores the real mouse. When the window has focus, nothing changes and the game behaves exactly like vanilla.

It was written for one setup: Jeff plays in one window with keyboard and mouse, and Lilah plays in a second window with a controller (Controlify, with "Out of Focus Input" on). Before this mod, every chest or menu Lilah opened or closed yanked Jeff's mouse cursor into her window.

Install it in **Lilah's instance only**. Jeff's game doesn't need it.

## Install (Prism Launcher)

1. Download `mouse-guard-1.0.0.jar` from the [latest release](https://github.com/Dierks27/MouseGuard/releases/latest).
2. In Prism, right-click Lilah's instance → **Folder** → open the `mods` folder.
3. Drop the jar into `mods`.
4. Restart her game.

Nothing else to install. It needs only Fabric Loader (no Fabric API needed). Controlify is optional: if it's there, Mouse Guard also guards Controlify's cursor code.

## Settings

The first launch creates `config/mouse-guard.json` in the instance folder (Prism: right-click the instance → Folder → `config`):

```json
{
  "enabled": true,
  "debug": false
}
```

- `enabled`: `false` turns the mod off without removing the jar.
- `debug`: `true` writes every blocked cursor call (with a short stack trace) and a summary of ignored mouse input to the game log (`logs/latest.log`). If anything still steals the mouse, turn this on and send the log.

Restart the game after changing the file.

## How it works

Minecraft 26.x uses **SDL3** (not GLFW) for its window and mouse. The real cursor is moved by `SDL_WarpMouseInWindow` and captured by `SDL_SetWindowRelativeMouseMode`. On Windows the warp moves the OS cursor even when the window isn't focused.

| Mixin | Target (26.3 / Controlify 3.5.3) | While unfocused |
|---|---|---|
| `InputConstantsMixin` | `com.mojang.blaze3d.platform.InputConstants.grabMouse(Window,double,double)` and `releaseMouse(Window,double,double)`, called by `MouseHandler.grabMouse/releaseMouse` and `Window.onResize` | Skips the cursor warp and the relative-mouse-mode change. The game's own state (`mouseGrabbed`, x/y) is still updated by the caller, so the game and Controlify carry on as if it happened. |
| `SDLEventHandlerMixin` | `com.mojang.blaze3d.platform.SDLEventHandler.handleMouseMotionEvent / handleMouseButtonEvent / handleMouseWheelEvent` | Drops **real** mouse events, so the camera doesn't move, nothing is clicked, and Controlify doesn't flip to keyboard/mouse mode. Controlify's virtual mouse sends its events straight to `MouseHandler`, so the controller keeps working. A button release still goes through if its press did, so no button gets stuck "held". |
| `WindowMixin` | `com.mojang.blaze3d.platform.Window.onFocus(boolean)` | On focus gain, applies whatever cursor state the game wants now (grabbed → relative mouse mode; otherwise a normal cursor), but only if something was skipped. |
| `compat.controlify.CursorUtilsMixin` (only when Controlify is loaded) | `dev.isxander.controlify.utils.CursorUtils.setPosition` and the `SDL_SetWindowRelativeMouseMode` call in `setVisibility` | Skips the cursor warp and the relative-mode change. |

"Focused" means both Minecraft's `Window.isFocused()` and SDL's `SDL_WINDOW_INPUT_FOCUS` flag say so.

## Manual test

Set-up: both games open, Jeff's window focused, Lilah on her controller in her window.

1. Lilah opens and closes a **chest**, **crafting table**, **inventory** and the **pause menu**, 10 times each. ✅ Jeff's cursor never moves.
2. Jeff moves his mouse across her window without clicking, and scrolls over it. ✅ Her camera doesn't move, her screen doesn't change, her hotbar slot doesn't change, Controlify stays in controller mode.
3. Jeff clicks into her window. ✅ Her game takes the mouse normally and keyboard/mouse works there. He clicks back into his own window. ✅ His game works.
4. The whole time, her controller keeps working, including in chest screens (Controlify's virtual mouse and snapping).
5. Set `"enabled": false` in `config/mouse-guard.json` (or remove the jar) and restart her game. ✅ The bug comes back, which proves the mod is what fixed it. Set it back to `true` afterwards.

## Building

Needs JDK 25.

```bash
./gradlew build
```

The jar is in `build/libs/`. `./gradlew test` runs the unit tests. `./gradlew runClient -PwithControlify` starts a dev client with Controlify 3.5.3 loaded.

## License

MIT
