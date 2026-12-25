# SellGUI 1.0.0

A menu for EssentialsX selling. Needs Paper 26.3, EssentialsX and your economy setup.

## Build and install
1. Run `gradle build`.
2. Put `build/libs/SellGUI-1.0.0.jar` in `plugins`, remove older versions, restart.

## Use
`/sell` opens the menu. SELL sells. Closing returns the items.

## Reload
`/sellgui reload` (OPs) closes open menus and returns the items. It does not load a new jar.

## Permissions
`essentials.sell` and `essentials.sell.bulk`

## Essentials config
`sell` must not be in `overridden-commands` or `disabled-commands`.

## Known limits
- `/esell` and `/essentials:sell` are blocked while you carry a filled shulker box or bundle.
- Items in an open menu can be lost if the server crashes.
