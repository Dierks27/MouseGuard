For two Minecraft windows on one PC: keeps the controller player's window from stealing the mouse, and now also helps when her **picture stands still while the game goes on**.

For **Minecraft 26.3** with Fabric Loader 0.19 or newer. Works with **Controlify 3.5.3 and 4.1.0**. Client-only. Fabric API is not needed.

### New in 1.1.0

- **Against the frozen picture (Windows):** asks Windows not to lay a still copy over the window when it wrongly thinks the game hangs, and lets the window answer Windows once a second.
- **Freeze watch:** if the picture stands still anyway, `logs/freeze-watch.txt` says when, for how long, and what the game was doing. Send that one file after the next freeze. No names or addresses are in it.
- **You can help it:** when her picture stops, write just `freeze` into the chat of the *other* game, and `back` when it moves again. Her game notes the time and what it sees at that moment. Of the chat, the file only says that one of these words came: never who wrote it, never any other line.
- **Lost picture:** if the game has lost its drawing surface, it tries again by itself.
- **Controlify 4:** the mouse guard works there too. Use this version before updating Controlify.
- New switches in `config/mouse-guard.json`; an existing file gets them added.

We think we know the cause, but it is not proven, and this version may not cure it. If the picture freezes again, press Alt+Tab to that window, then send the file.

### Install (the controller player's instance only)

1. Download `mouse-guard-1.1.0.jar` below.
2. In Prism, right-click her instance → **Folder** → open the `mods` folder.
3. Drop the jar into `mods` and delete `mouse-guard-1.0.0.jar`.
4. Restart her game.

See the [README](https://github.com/Dierks27/MouseGuard#settings) for the switches and how to send the file.
