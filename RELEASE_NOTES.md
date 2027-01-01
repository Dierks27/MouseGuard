For two Minecraft windows on one PC: keeps the controller player's window from stealing the mouse, and now also helps when her **picture stands still while the game goes on**.

For **Minecraft 26.3** with Fabric Loader 0.19 or newer. Works with **Controlify 3.5.3 and 4.1.0**. Client-only. Fabric API is not needed.

### New in 1.1.0

- **Against the frozen picture (Windows):** Windows no longer lays a still copy over the window when it wrongly thinks the game hangs, and the window answers Windows once a second.
- **Freeze watch:** if the picture stands still anyway, `logs/freeze-watch.txt` says when, how long and why. Send that one file after the next freeze. No names, chat or addresses are in it.
- **Lost picture:** if the game has lost its drawing surface, it tries again by itself.
- **Controlify 4:** the mouse guard works there too. Use this version before updating Controlify.
- New switches in `config/mouse-guard.json`; an existing file gets them added.

The cause of the freezes is very likely, not proven. If it happens again, the file will tell.

### Install (the controller player's instance only)

1. Download `mouse-guard-1.1.0.jar` below.
2. In Prism, right-click her instance → **Folder** → open the `mods` folder.
3. Drop the jar into `mods` and delete `mouse-guard-1.0.0.jar`.
4. Restart her game.

See the [README](https://github.com/Dierks27/MouseGuard#settings) for the switches and how to send the file.
