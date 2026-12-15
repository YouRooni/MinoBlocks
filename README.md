# MinoBlocks (Mino)

**English** | [Русский](README.ru.md)

A fair, ad-free 8×8 block puzzle - a clean alternative to Block Blast without rigged "death deals" or dark patterns.

**[Play in browser](https://yourooni.github.io/MinoBlocks/)** · **[Download APK](https://github.com/YouRooni/MinoBlocks/releases/latest)**

## Why

Popular block puzzles secretly analyze your board gaps and feed unsolvable trios to break streaks and force ad revives. **Mino** deals pieces from an open weighted bag (`FairDealer`) - every run is 100% fair and relies purely on your decisions.

## Gameplay

Place sets of three pieces onto an 8×8 grid, clear full rows and columns, and keep a combo streak alive across turns. Matching colors snap together for small extra points, and clearing a single-color line awards a rare bonus. Difficulty scales naturally as your score grows, with no hidden sabotage.

## Build

```bash
./gradlew :composeApp:assembleDebug
./gradlew :composeApp:wasmJsBrowserDistribution
```

## License

[CC BY-NC-SA 4.0](LICENSE) - open source with attribution required, noncommercial use only, share-alike.
