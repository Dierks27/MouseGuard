Stops Lilah's Minecraft window from stealing Jeff's mouse cursor.

While this game's window does not have focus, it never moves or captures the real mouse cursor, and it ignores the real mouse. When the window has focus, the game behaves exactly like vanilla.

For **Minecraft 26.3** with Fabric Loader 0.19 or newer. Checked against **Controlify 3.5.3+mc26.3**. Client-only. Fabric API is not needed.

### Install (Lilah's instance only)

1. Download `mouse-guard-1.0.0.jar` below.
2. In Prism, right-click Lilah's instance → **Folder** → open the `mods` folder.
3. Drop the jar into `mods`.
4. Restart her game.

Nothing else to install.

### Settings

`config/mouse-guard.json` (created on first launch):

- `"enabled": false` turns the mod off without removing the jar.
- `"debug": true` logs every blocked cursor call (with a short stack trace) to `logs/latest.log`.

Restart the game after changing it.

See the [README](https://github.com/Dierks27/MouseGuard#manual-test) for the manual test list.
