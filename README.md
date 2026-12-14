<div align="center">

<img src="docs/icon.png" width="128" alt="">

# Shrink Beyond

**Eat a red mushroom and you are as small as a single pixel.**

A mod for Minecraft 26.4 and 1.21.1 on Forge. [Download the latest version](https://github.com/jannispkz/shrink-beyond/releases)

<img src="docs/media/shrink.webp" width="100%" alt="A player eats a red mushroom next to a tiny village, shrinks, and walks into it">

</div>

Grass blades become trees, a cow becomes a mountain, and you dig and build with blocks one pixel wide. Eat a brown mushroom to be big again, or keep eating them and tower over the trees.

Made for survival with friends. Everything uses normal items, the normal inventory and normal crafting.

## Build a tiny world

| ![A tiny village under cherry trees, with a normal player behind it](docs/media/village.webp) | ![The same village seen from its street](docs/media/street.webp) |
|:---:|:---:|
| A village that fits on a patch of grass | The same village from inside |
| ![Digging diamonds out of an ore pixel by pixel](docs/media/mine.webp) | ![The village at night with lanterns](docs/media/night.webp) |
| Dig out the diamonds, one pixel at a time | Little lanterns light it up at night |

- Every pixel you dig gives you a tiny piece. Craft with them in the normal crafting grid.
- Almost every block has a little one that works: doors, beds, chests, furnaces, signs, brewing stands and many more.
- Tools, weapons, armour, food, potions, boats and elytra come in your size too.
- Build a frame of tiny obsidian and light it, and you have a little Nether portal. It leads to one just as little on the other side.
- Press **R** to dig and build wider, and **Ctrl+Z** to undo.
- Falls do not hurt while you are tiny.

## Make it move

| ![A tiny player flips a lever and a row of little pistons and lamps lights up a big lamp](docs/media/redstone.webp) | ![Riding a tiny minecart between the legs of a cow and past flowers as tall as trees](docs/media/cart.webp) |
|:---:|:---:|
| Little redstone can power big redstone, and the other way round | Lay little rails and ride |
| ![Driving the toy car through the village](docs/media/car.webp) | ![Tiny chickens follow a player through a tiny farm](docs/media/farm.webp) |
| Drive a toy car, made from red wool and iron nuggets | Plant tiny seeds and keep tiny chickens |

## You are not alone

<img src="docs/media/bee.webp" width="100%" alt="A tiny player rides a bee over a tiny village and the cherry trees behind it">

- Win over a rabbit, a chicken or a bee with normal food it likes, then climb on with an empty hand. Rabbits are fast and leap high, chickens glide down from any height, and bees fly where you look.
- Spiders your size come out in the dark, and they climb after you. Light keeps them away, and a game rule turns them off.
- Hide in grass, flowers and leaves. Monsters lose sight of you there, as long as you do not sprint.
- Somebody tiny was here before you. Look closely at the feet of trees, next to flowers, and in and around village houses.

## Climb into things

<img src="docs/media/chest.webp" width="100%" alt="Inside a dark chest, a friend opens the lid and looks in">

- Sneak and right click a chest, barrel or shulker box with an empty hand to get inside. What is stored in it lies around you. Dig through the wall to get out.
- Climb into a furnace, bee hive or carved pumpkin through its opening, or dig your way into a bookshelf. Some of them do something while you are in there.
- Fit through fences, iron bars and the windows in doors, and climb chains.

## Bring friends

<img src="docs/media/shoulder.webp" width="100%" alt="A tiny player sits on the shoulder of a friend who is walking">

- Right click a tiny friend with an empty hand to carry them on your shoulder.
- Friends who shrink with you land near you.

## Get huge

<img src="docs/media/giant.webp" width="100%" alt="A friend grows into a giant and walks over a village towards the player">

Eat a brown mushroom at your normal size and you are 4 times as big. Eat another one and it is 16 times, and then 64 times if you have open sky above you. Red mushrooms bring you back down, one size at a time.

- At 4 times your size walls still hold, but you walk straight through leaves.
- At 16 times, walking into a cliff breaks your way through it, jumps leave craters, and houses do not survive you. Chests and furnaces stay safe in the rubble.
- At 64 times you are taller than the clouds, and friends see you walk from far away.
- Crouch to be careful. You then hurt nobody and break nothing while walking, and a punch takes just one block.
- Keep eating and see how far it goes.

Protected land stays safe from giants and from tiny players. If your friends like their houses, turn the damage off with a game rule or in the [settings](#settings-for-your-server).

## Go beyond

<img src="docs/media/cracks.webp" width="100%" alt="Shrinking further until the cracks between the pixels open up">

Once you are tiny, hold **,** (comma) to shrink even further. The cracks between the pixels open up beneath you. Fall in, and see how far down it goes.

## Controls

| Key | What it does |
|---|---|
| Eat a red mushroom | One size smaller |
| Eat a brown mushroom | One size bigger |
| **,** (hold) | Even smaller once you are tiny, or down a size when huge |
| **.** (hold) | Back up until you are tiny again, or even bigger when huge |
| **R** | Change how wide you dig and build |
| **Ctrl+Z** | Undo |

- The keys stop at tiny and at 4 times your size. From there, only a mushroom takes you back to normal.
- Lost your mushrooms? Nibble one that grows in the world. In the End, hold the bigger key to grow all the way back.
- You can change all keys in the controls menu. It also shows the right letters for your keyboard: on a German one, undo is Ctrl+Y.

## Game rules

| Minecraft 26.4 | Minecraft 1.21.1 | What `false` does |
|---|---|---|
| `/gamerule shrinkbeyond:giant_stomping false` | `/gamerule giantStomping false` | Giants break nothing |
| `/gamerule shrinkbeyond:tiny_monsters false` | `/gamerule tinyMonsters false` | No spiders your size |

## Settings for your server

Every world has a file `serverconfig/shrinkbeyond-server.toml` in its folder. Open it in a text editor. What you save counts right away, and nobody else needs the file.

| Setting | Normally | What it does |
|---|---|---|
| `biggestSize` | `"unlimited"` | `"normal"` means no giants, or stop at `"4x"`, `"16x"` or `"64x"` |
| `smallestSize` | `"unlimited"` | `"normal"` means nobody shrinks, or stop at `"tiny"` or `"speck"` |
| `burstOut` | `true` | Growing without room breaks what is in the way |
| `breakBlocks` | `true` | Giants break blocks by walking, landing and punching |
| `hurtOthers` | `"everyone"` | Who giants hurt by accident: also `"creatures"` or `"nobody"` |
| `blocksPerTick` | `3000` | How fast giants break things, lower it if the server lags |
| `fitThroughGaps` | `true` | Tiny players fit through fences, iron bars and holes in doors |
| `pickUpPlayers` | `true` | Bigger players can pick up smaller ones |
| `littleHomes` | `100` | How many percent of the little homes are built in new parts of the world |

Making a modpack? Put your file into the `defaultconfigs` folder, and every new world starts with it.

## Install

1. Install Forge: [67.0.4](https://files.minecraftforge.net/net/minecraftforge/forge/index_26.4.html) or newer for Minecraft 26.4, or [52.1.20](https://files.minecraftforge.net/net/minecraftforge/forge/index_1.21.1.html) or newer for Minecraft 1.21.1.
2. Put the [latest version](https://github.com/jannispkz/shrink-beyond/releases) of the mod for your Minecraft version into your `mods` folder.
3. Playing with friends? The server and every player need the mod, all in the same version.

A world from Minecraft 1.21.1 can move to 26.4 with everything tiny in it. Make a copy of the world first, there is no way back.

What changed in each version is in the [changelog](CHANGELOG.md).

## Credits

Inspired by [Sock 4: Sock Lops](https://youtu.be/IWlXxoz6Gpc?t=296) by David Firth, the Gulliver mod and the Tiny Blocks mod.

Made by [@jannispkz](https://x.com/jannispkz). Follow me on X for more.

Free to use and change under the [MIT license](LICENSE).
