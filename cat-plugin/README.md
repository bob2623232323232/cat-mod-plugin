# CatPlugin

Paper 1.21.11 server plugin for the **Cat** client mod (1.1+). Players who have the mod see exactly how everyone sits, lays
and poses, and you can define your own poses in `config.yml`. Players without the mod still see a normal seated player
(invisible seat), so nothing breaks for them.

## Install
Build with `mvn package` (Java 21) or let the GitHub Action build it, then drop `target/CatPlugin.jar` in `plugins/`.
Players need the Cat mod 1.1.0 or newer. No other setup.

## Commands
- `/sit [pose]`, `/lay`, `/stand`
- `/pose <name>` , `/pose list`, `/pose reload` (needs `cat.admin`)

Players with the mod can also use the mod's own `/pose`, the O panel's Pose action, or friends saying a pose name.

## Custom poses
Add a block under `poses:` in `config.yml` and run `/pose reload`. Angles are degrees `[x, y, z]`, leave a part out to leave it
alone. Parts: `head, body, right-arm, left-arm, right-leg, left-leg`. `y` lowers the model in pixels, `lay: true` lies flat,
`permission:` limits it. Mod users get new poses when they join (or after reload, instantly).

Players can also make their own poses in the mod (`config/cat-poses.json`); those are shared with everyone if
`allow-client-poses` is true and the player has `cat.custom`.

## Permissions
`cat.use` (default true), `cat.custom` (default true), `cat.admin` (op).

## Tuning the seat
If seated players sink into the floor or float, change `seat-y-offset` in `config.yml`.
