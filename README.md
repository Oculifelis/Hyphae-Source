# Hyphae

Hyphae grows a fungal web under Complicated Trees and breeds new fungi on it. Two trees with different mating types that reach the same fallen log or mob's remains fuse and fruit a child strain. There are 121 fungi in 19 shapes, from crusts and shelf brackets to parasols and puffballs, and the rarest glow at night.

Requires [Complicated Trees](https://www.curseforge.com/projects/1794603). Minecraft 26.1.2 and 26.2 (NeoForge). Jade is optional.

Datapacks set every mating type, tree kind, fungus, rot family and fusion rule (the `hyphae:mating_type`, `hyphae:tree_kind`, `hyphae:fungus`, `hyphae:rot_family` and `hyphae:rules` registries), plus the web settings.

## The web

A Hyphae Spore used on a grown tree starts a web. Trees that then grow within twelve blocks of a linked tree join it, and cutting a tree takes it out again. The web shows above ground in seven stages, from faint wisps to webbed soil that spreads and goes dense on large webs. Every linked tree has a vigour value that it shares with the trees it links to. Vigour grows with the number of trees it links to, the days it spends in the web and feeding. Bone meal on the trunk feeds a tree a little, and a spore feeds it a lot. Webbed soil digs up as dirt and takes saplings.

## Breeding

Every tree on a web carries one of four mating types, shown by red, blue, yellow or green gills. A spore gives its tree a random type, and a tree that grows into a web copies its nearest neighbour. A new web is therefore all one type until a spore is used on a linked tree, which changes that tree to another type. When two trees of different types both reach something rotting, their strains fuse there and a child fungus fruits on it. Trees with more vigour fuse up to twice as fast and give rare fungi more often. The child stays until the rotting thing is gone, and the weaker tree of the two carries its fungus.

## Rot

A log, bamboo block or hay bale laid on its side on web ground near a web tree starts to rot by itself, and a spore starts any of them next to the web by hand, mushroom blocks too. A mob that dies on or above solid ground near a web leaves remains, except golems. Each one rots through three stages of fungi from its own family. There are 38 families.

## Config

`hyphae-startup.toml` turns off whole groups: mating types, fusion, wood rot, corpse rot, rare glow and the Jade readout. A group that is off registers nothing.

## Building

`./gradlew build -PmcTarget=26.1.2` or `-PmcTarget=26.2`. Put the Complicated Trees and Complicated Bees jars for that Minecraft version in `libs/<mc>/` first, and Jade's too for the readout. Jars land in `build/<mc>/libs`.

## Credits and license

Made by Oculifelis. The Hyphae Spore texture is from Unused Textures by Malcolm Riley, CC BY 4.0 (see `CREDITS.md`). Hyphae is GPL-3.0 licensed.
