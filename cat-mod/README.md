# Cat

Client-side Fabric mod for Minecraft **1.21.11**. Pick friends from your server's player list; when one of them says
**sit**, **lay down**, **jump**, **spin**... in chat, your player does it.

Open the panel with **O** (rebind in Controls > Misc > "Open Cat").

## How it works
- **Friends tab**: click players that are online to pick them, or type a name and press Add. Only picked friends are obeyed.
- **Commands tab**: rules are "phrase -> action". Defaults: sit / sit down, lay down / lie down / lay, stand up / get up / stand.
  Add your own phrases, switch rules off, or press Test.
- **Settings tab**: wait time, optional trigger word (e.g. `obey`), plugin-chat reading, notice, theme, and optional server commands.

Actions: **Sit**, **Lay down**, **Stand up**, plus **Command** (run any chat command) and **Say**.
The mod adds `/sit`, `/lay` and `/stand` itself, so no server plugin is needed. Sit bends your legs and lowers your model, Lay
lays your player flat. The pose ends when a friend says stand up or you press a movement key.

**Everyone with Cat can see it.** The server only passes on "crouching", so Cat sends a small signal with it: a quick crouch-tap
pattern before the pose (1 tap + hold = sit, 2 taps + hold = lay). Other Cat users spot the pattern and draw you sitting or lying
while you stay still. Players without Cat just see you crouching. Press F5 to see yourself.
Optional: if your server has real /sit, /lay or /stand (GSit...), put them in Settings > Server commands and friends' orders use those.

Normal chat is trusted by sender. For chat that server plugins format ("[VIP] Alex: sit") the line must start with the
friend's name (after rank tags), so other players can't fake it by typing a friend's name mid-message.

## Poses and the Cat server plugin (new in 1.1)
Besides Sit and Lay there are more poses: `cross` (cross-legged), `knees` (hug knees), `relax` (lean back). Use `/pose <name>`,
`/pose list`, or the new **Pose** action in the Commands tab (argument = pose name, e.g. friend says "cross" -> `cross`).

**Make your own:** edit `config/cat-poses.json` (created on first start, has an example) and run `/pose reload`.
Angles are degrees `[x, y, z]`; leave a part out to not touch it; `y` lowers the model in pixels (16 = one block); `"lay": true` lies flat.

**With the Cat server plugin** (`cat-plugin/`, Paper 1.21.11) everyone who has the mod sees exactly how you sit, with no crouch-tap
trick, and the server can define its own poses that everyone with the mod gets automatically. Your own custom poses are sent to
other players too (the server owner can turn that off). Without the plugin the old crouch-tap signal still works for sit and lay.

## Building
`gradle build` (Java 21, Loom 1.14, Mojang names). The jar is `build/libs/cat.jar`. The GitHub Action in
`.github/workflows/build.yml` builds it on every push and uploads the jar as an artifact.
Config is saved to `config/cat.json`.


## Pose editor (`/cat config`)
Type `/cat config` in chat to open the pose editor. You see the pose on your own player while you move the sliders, can make your own poses, and can change the built-in ones (sit, cross, knees, relax). Press **Save** to write them to `config/cat-poses.json`, **Save & use** to try it in the world, and **Copy YAML** to paste a pose into the server plugin's `config.yml`.
Note: `/sit` and `/pose <name>` typed in chat are handled by the mod itself, so they use the mod's poses (yours first, then the built-in ones), not the plugin's config.
