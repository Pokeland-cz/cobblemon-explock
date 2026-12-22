# Cobblemon ExpLock

A server side mod to lock a pokémon's exp gain.<br>
This is a server side mod, so must be installed on server, not client.
<br><br>
## Installation
Put the .jar file in the "mods" folder
**Requires Cobblemon and Fabric API**
<br><br>
## Commands
- `/explock <slot>`: locks exp gain. If the pokémon already has a lock or a level cap, removes it.
- `/explock <slot> <level>`: lets the pokémon gain exp only up to that level.
- `/explock all`: locks exp gain for the whole party, or unlocks it if everything is already locked. Pokémon with a level cap are skipped.
- `/explockstatus <slot>`: shows the current state.

Example: locking my first pokémon exp gain will be `/explock 1`

A candy that would go over the level cap is still fully consumed.
After a battle you get a message for each pokémon that gained less or no exp because of its lock or level cap.
A lock stays on the pokémon after a trade, the new owner can remove it with `/explock <slot>`.
<br><br>
## Permissions
By default all players can use the commands. This mod supports LuckPerms:
- `explock.toggle` for `/explock`
- `explock.status` for `/explockstatus`

<br><br>

### Discord
Join my [discord server](https://discord.gg/tExFemXyJS) if you need support for one of my mods!

## Showcase
![Screenshot](https://i.imgur.com/Xb36ybo.png)
