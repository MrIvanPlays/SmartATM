# 🏧 SmartATM

[![Build](../../actions/workflows/build.yml/badge.svg)](../../actions/workflows/build.yml)
[![Latest release](https://img.shields.io/badge/download-latest-brightgreen.svg)](../../releases/latest)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

**Physical ATMs for Paper servers.** Turn a block into an ATM, hand out bank cards with PINs, and let players
carry their money as banknotes that can be traded, dropped, robbed, and only ever cashed in once.

![The three ATM menus](docs/media/menus.svg)

![A bank card and a banknote](docs/media/items.svg)

<sub>Illustrations of the default menus and items, not in-game screenshots.</sub>

## ✨ Features

- **Real ATMs in your world.** Any block that can store data works: player heads, ender chests, barrels, signs…
  They are protected from players, explosions, water and pistons.
- **Bank cards with PINs.** Too many wrong guesses block the card. Ordering a new one cancels the old one.
- **Robberies, if you want them.** By default, a stolen card works for anyone who knows its PIN. One setting
  turns that off.
- **Banknotes with serial numbers.** Each serial pays out once, so duped copies are worthless, and your staff is
  told when somebody tries to deposit one.
- **Native menus.** Built with Minecraft's own dialogs. No resource pack, no chest menus.
- **Kind to your tick.** Database queries run off the main thread.
- **Your words.** Every message is configurable with [MiniMessage](https://docs.papermc.io/adventure/minimessage/format/).

## 📦 Installation

You need:

- [Paper](https://papermc.io/downloads/paper) 26.1 or newer and Java 25
- [Vault](https://www.spigotmc.org/resources/vault.34315/) or [VaultUnlocked](https://modrinth.com/plugin/vaultunlocked)
- An economy plugin that supports Vault, such as [EssentialsX](https://essentialsx.net/)

Then:

1. Download the jar from the [latest release](../../releases/latest).
2. Put it in your `plugins` folder and restart the server.
3. Place a block, such as an ender chest, look at it and run `/atm create`.

## 💳 Using an ATM

| Right-click holding | What happens |
|---|---|
| Nothing, or any other item | Choose a PIN and order a card |
| A bank card | Enter its PIN, then withdraw money or deposit all banknotes you carry |
| A banknote | You are told to use a card |

Withdrawals and deposits always use the balance of the card's **owner**, no matter who is holding it.

## 🔧 Commands and permissions

| Command | Permission | Description |
|---|---|---|
| `/atm help` | `smartatm.help` | Lists the commands you can use |
| `/atm info` | `smartatm.info` | Shows the plugin's version and whether there is a newer one |
| `/atm create` | `smartatm.create` | Turns the block you are looking at into an ATM |
| `/atm remove` | `smartatm.remove` | Turns the ATM back into a normal block |
| `/atm block <player>` | `smartatm.block` | Blocks a player's card, even if they are offline |
| `/atm reload` | `smartatm.reload` | Reloads the configuration |

| Permission | Default | Description |
|---|---|---|
| `smartatm.use` | everyone | Using ATMs |
| `smartatm.notify` | operators | Being told about duped or otherwise invalid banknotes |

`/smartatm` and `/satm` work as well. The command permissions are for operators by default.

## ⚙️ Configuration

The main settings in `plugins/SmartATM/config.yml`:

| Setting | Default | Description |
|---|---|---|
| `updateCheck` | `true` | Whether to ask GitHub for a newer version on startup and in `/atm info` |
| `robbedCardsWork` | `true` | Whether a card works for anyone who knows its PIN, or just for its owner |
| `maxWrongPins` | `3` | How many wrong PINs in a row block a card |
| `firstCardFee` | `0` | What a player's first card costs |
| `cardFee` | `100` | What every card after the first one costs |
| `banknoteType`, `cardType` | `paper` | The items used for banknotes and cards |

Names, lore and all messages can be changed there too.

> [!TIP]
> Players who only have banknotes can't pay for a card, so think twice before raising `firstCardFee`.

## 🔒 Good to know

- **Duped banknotes:** the first copy deposited wins. Whoever tries to deposit one later isn't necessarily the one
  who duped it.
- **PINs** are stored as salted hashes and never pass through chat or commands, but they are visible on screen
  while typing.
- **Banknotes are still items.** With the default material they can be used up like any other paper, for example
  in crafting.
- **Keep `banknotes.db` safe.** It holds the cards and the value of every banknote in circulation.

## 🛠️ Building

With Java 25 installed:

```sh
./gradlew build
```

This also checks the formatting ([open-java-format](https://openjavaformat.dev/), through Spotless). To format the
code, run `./gradlew spotlessApply`.

The jar ends up in `build/libs`. Builds from GitHub Actions carry their build number as the version, such as
`1.0-b42`; local ones are called `1.0-bunknown`. Every push to the default branch is released automatically.

To try it on a test server with Vault and EssentialsX already set up:

```sh
./gradlew runServer
```

## 📄 License

SmartATM is available under the [MIT License](LICENSE).
