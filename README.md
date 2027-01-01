# Mouse Guard

A tiny client-side Fabric mod for Minecraft **26.3**, for running two Minecraft windows on one PC.

**What it does:** while this game's window does **not** have focus, the game never moves or captures the real mouse cursor and ignores the real mouse. When the window has focus, nothing changes and the game behaves exactly like vanilla.

It was written for one setup: Jeff plays in one window with keyboard and mouse, and his daughter plays in a second window with a controller (Controlify, with "Out of Focus Input" on). Before this mod, every chest or menu she opened or closed yanked Jeff's mouse cursor into her window.

Install it in **her instance only**. Jeff's game doesn't need it.

## New in 1.1.0: when her picture stands still

Now and then her picture froze for a while and came back by itself, while the game's sound went on. 1.1.0 does three things about that:

1. **It tries to prevent it.** The most likely cause is that Windows wrongly believes her game has hung. Several players report exactly that with Controlify 3 once the window has lost the focus ([#951](https://github.com/isXander/Controlify/issues/951), [#1013](https://github.com/isXander/Controlify/issues/1013)). Windows then lays a still copy of the picture over the running game. Mouse Guard asks Windows not to do that for her game, and lets her window answer Windows once a second. Nobody could test on the PC in question whether this is the cause there, or whether it is enough, so:
2. **It keeps watch.** If no new picture appears for a second, or Windows calls her window "not responding", the file `logs/freeze-watch.txt` says when, for how long, and what the game was doing. Some causes it can only write down, not cure: a graphics card busy with the other game, or a PC short of memory.
3. **It works with Controlify 3.5.3 and 4.1.0.** Controlify 4 moved some of its code; Mouse Guard 1.0.0 would silently stop guarding that part of the mouse there. Controlify 4 also brings a newer controller library; one player reports in #1013 that the false "not responding" was gone with it. So updating Controlify is the stronger cure, if this is the cause. Copy her `config` folder first: Controlify 3 can't read the settings of Controlify 4.

### If it freezes again: flag it, bring the picture back, then send one file

1. Write `freeze` into the chat of the **other** game, nothing else in the line, and `back` when her picture moves again. Her game notes the time and what it sees at that moment, even while it stands still. Then press **Alt+Tab** until her window is in front; a click into it may not be enough. Waiting helps too.
2. In Prism, right-click her instance → **Folder** → open `logs` (in some versions inside `minecraft` or `.minecraft`).
3. Send `freeze-watch.txt`. It can be taken while the game runs.

The file stays under 1 MB. It contains times, window states, memory use, the names of the graphics card and the mods, and what the program was doing. It contains no player names, server addresses, folder paths or window titles. To catch the two words, the mod looks at the chat lines that arrive; the file only says that "freeze" or "back" came and when, never who wrote it, and never any other line.

The file has three kinds of entries:

- **FREEZE**: no new picture for a second or more. The last line says whether the whole game stood still or only its picture, and the longest time without one.
- **NOT RESPONDING**: the game went on drawing, but Windows held its window for dead. With Windows' still copies switched off, she may not have seen anything of it. If this happens every few seconds, it is summed up once a minute.
- **FLAG**: somebody wrote `freeze` or `back` in the chat. Below it stands what the watch saw at that moment. The most telling case is "sees nothing of it; the game itself thinks it is drawing normally". After `back` it also says how long it was, and whether pictures came in between.

If a freeze was *not* noticed or flagged, the file is useful too: every five minutes it says "all well", with the longest gap between two pictures. That would mean the game and Windows both thought everything was fine, and may point to the graphics driver or an overlay.

Windows may no longer write "(Not Responding)" into the title of her window, because that belongs to the still copy. The file tells it instead.

## Install (Prism Launcher)

1. Download `mouse-guard-1.1.0.jar` from the [latest release](https://github.com/Dierks27/MouseGuard/releases/latest).
2. In Prism, right-click her instance → **Folder** → open the `mods` folder.
3. Drop the jar into `mods`. Delete the older `mouse-guard` jar there.
4. Restart her game.

Nothing else to install. It needs only Fabric Loader (no Fabric API needed). Controlify is optional: if it's there, Mouse Guard also guards Controlify's cursor code.

## Settings

The first launch creates `config/mouse-guard.json` in the instance folder (Prism: right-click the instance → Folder → `config`):

```json
{
  "enabled": true,
  "debug": false,
  "noGhostWindow": true,
  "stayResponsive": true,
  "recoverPicture": true,
  "noIdleLimitWithController": false,
  "freezeWatch": true,
  "chatFlags": true
}
```

- `enabled`: `false` turns the mod off without removing the jar.
- `debug`: `true` writes every blocked cursor call (with a short stack trace) and a summary of ignored mouse input to the game log (`logs/latest.log`). If anything still steals the mouse, turn this on and send the log.
- `noGhostWindow` (Windows): asks Windows not to lay a still copy over her window when it thinks the game hangs. The price: should the game ever really hang, its window can't be moved or closed by mouse; the Task Manager still can.
- `stayResponsive` (Windows): sends her own window one empty message every second, so Windows sees it answer. It doesn't touch focus, mouse or keyboard.
- `recoverPicture`: if the game has lost its drawing surface and doesn't try again by itself, or wrongly thinks it is minimised, it is told to set the picture up again, as if the window had been resized. Happens after two seconds, then every five.
- `noIdleLimitWithController`: while a controller is connected, no 30 or 10 pictures a second after 1 or 10 minutes without input. **Off**, because it makes the graphics card work for nobody, which could slow down the other window. Controlify already counts button presses and stick movements as input.
- `freezeWatch`: writes `logs/freeze-watch.txt`.
- `chatFlags`: the freeze watch notes when a chat message is nothing but `freeze` (or `freezes`, `freezing`, `froze`, `frozen`) or `back` (or `is back`, `unfrozen`). Capitals and `. ! ?` don't matter. "Don't freeze" or "come back" don't count. Chat must not be hidden in her game's chat settings, or the server doesn't send the line. `false`: the mod doesn't look at the chat at all.

A file from version 1.0.0 gets the new switches added at the first start. Restart the game after changing the file.

## How it works

Minecraft 26.x uses **SDL3** (not GLFW) for its window and mouse. The real cursor is moved by `SDL_WarpMouseInWindow` and captured by `SDL_SetWindowRelativeMouseMode`. On Windows the warp moves the OS cursor even when the window isn't focused.

| Mixin | Target (26.3 / Controlify 3.5.3 and 4.1.0) | While unfocused |
|---|---|---|
| `InputConstantsMixin` | `com.mojang.blaze3d.platform.InputConstants.grabMouse(Window,double,double)` and `releaseMouse(Window,double,double)`, called by `MouseHandler.grabMouse/releaseMouse` and `Window.onResize` | Skips the cursor warp and the relative-mouse-mode change. The game's own state (`mouseGrabbed`, x/y) is still updated by the caller, so the game and Controlify carry on as if it happened. |
| `SDLEventHandlerMixin` | `com.mojang.blaze3d.platform.SDLEventHandler.handleMouseMotionEvent / handleMouseButtonEvent / handleMouseWheelEvent` | Drops **real** mouse events, so the camera doesn't move, nothing is clicked, and Controlify doesn't flip to keyboard/mouse mode. Controlify's virtual mouse sends its events straight to `MouseHandler`, so the controller keeps working. A button release still goes through if its press did, so no button gets stuck "held". |
| `WindowMixin` | `com.mojang.blaze3d.platform.Window.onFocus(boolean)` | On focus gain, applies whatever cursor state the game wants now (grabbed → relative mouse mode; otherwise a normal cursor), but only if something was skipped. |
| `compat.controlify.CursorUtilsMixin` (only when Controlify is loaded) | `dev.isxander.controlify.utils.CursorUtils.setPosition` (in Controlify 4: `dev.isxander.controlify.impl.utils.CursorUtils`) and the `SDL_SetWindowRelativeMouseMode` call in `setVisibility` | Skips the cursor warp and the relative-mode change. |

"Focused" means both Minecraft's `Window.isFocused()` and SDL's `SDL_WINDOW_INPUT_FOCUS` flag say so.

### Against frozen pictures

- **The likely cause** is known from code and from other people's reports, not from a measurement on that PC. Controlify 3.5.3 brings its own SDL 3.4.12 and runs it on the render thread, next to the game's own SDL. That SDL has a second, filtered Windows message loop there, which the SDL in Controlify 4.1.0 no longer has. The game goes on drawing; Windows just covers it with a "ghost window".
- `DisableProcessWindowsGhosting` (user32, called once at start) switches ghost windows off for this process only.
- The empty message is `WM_NULL`, sent with `PostMessage` to our own window, and only while the game is fetching its events. That it keeps Windows content is an educated guess; that it does no harm is certain enough to have it on.
- `watch.FreezeWatch` is a thread of its own that looks four times a second at a few numbers the render thread leaves behind (`watch.GamePulse`), and asks Windows with `IsHungAppWindow`. Nothing waits for it. Stack traces are only taken during a freeze, once a second at first, at most thirty. Files are written by a second thread (`watch.ReportWriter`), so a slow disk holds up neither the watch nor the empty messages; if the disk was slow, the file says so.
- The flags from the chat (`mixin.watch.ChatMixin`) are taken at the head of `ClientPacketListener.handlePlayerChat`, `handleSystemChat` and `handleDisguisedChat`. The game runs these on the network thread first, where they only put the line in a queue, and again on the main thread; so the word is noted while the main thread stands still, and if it got to the line more than a second later, the file says so. A line that a server plugin has put together (`[Rank] Name: freeze`, `<Name> freeze`, `Name » freeze`) counts only if the word is all that follows the name. At most one flag a second of each word, and a hundred until the game restarts.
- The mixins in `mixin.watch` only take times and read flags. The one thing they change is the game's own "set up the surface again" flag, for `recoverPicture`. They have a mixin file of their own that is not `required`: if another mod or a later 26.3.x changes these places, the watch sees less or switches itself off, and the game still starts. The mouse guard itself stays strict.
- There is no "pretend click": a real one would need the focus, which is exactly what this mod must not take.

## Manual test

Set-up: both games open, Jeff's window focused, the second player on a controller in her window.

1. She opens and closes a **chest**, **crafting table**, **inventory** and the **pause menu**, 10 times each. ✅ Jeff's cursor never moves.
2. Jeff moves his mouse across her window without clicking, and scrolls over it. ✅ Her camera doesn't move, her screen doesn't change, her hotbar slot doesn't change, Controlify stays in controller mode.
3. Jeff clicks into her window. ✅ Her game takes the mouse normally and keyboard/mouse works there. He clicks back into his own window. ✅ His game works.
4. The whole time, her controller keeps working, including in chest screens (Controlify's virtual mouse and snapping).
5. Set `"enabled": false` in `config/mouse-guard.json` (or remove the jar) and restart her game. ✅ The bug comes back, which proves the mod is what fixed it. Set it back to `true` afterwards.
6. Drag her window by its title bar and hold it still for three seconds while she is in a world. ✅ `logs/freeze-watch.txt` has a new entry (holding the title bar really does stop the game on Windows).
7. Write `freeze` into the chat of the other game, and `back` a little later. ✅ The file has two new **FLAG** entries.

## Building

Needs JDK 25.

```bash
./gradlew build
```

The jar is in `build/libs/`. `./gradlew test` runs the unit tests. `./gradlew runClient -PwithControlify` starts a dev client with Controlify 3.5.3 loaded, `-PwithControlify=4.1.0` with that version. With `-Dmouseguard.devFreezeAt=200` in the game's Java arguments the game acts out three kinds of frozen picture after 200 ticks in a world, to try out the freeze watch and the recovery.

## License

MIT
