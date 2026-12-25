# Comic Translator: requirements and progress

Keep this file updated after every stage. The user is not an expert: explain things in plain language.

## Goal
A local desktop app that translates comics into English for the user's personal reading. The user opens a
downloaded comic file, the app reads the foreign text (mainly Simplified and Traditional Chinese), and shows
the English next to the original page.

Input: JPG, PNG, WEBP, image folders, CBZ/ZIP and PDF.

## Tech stack (chosen by the user)
Java 21, Maven, JavaFX, PaddleOCR models in ONNX format with ONNX Runtime for Java, Ollama for translation
(behind a swappable interface), Apache PDFBox, java.util.zip, a WEBP ImageIO plugin, SQLite, jpackage.

## Downloads and setup
- Check OS, memory, graphics card, disk space and what is already installed.
- Download and install everything the app needs: Java, Maven, libraries, OCR models, Ollama and a translation
  model suited to the computer.
- **Before downloading, list each item, its size and source, and wait for the user's OK.** Use official sources.
- If something needs the user to click or enter a password, give exact steps.
- Verify that each item works before moving on.
- Make a setup script so everything can be installed again.

## Everything stays in this folder (user's firm rule)
Deleting the project folder in Finder must remove everything. No terminal cleanup, no leftovers in hidden places.
- Use visible folder names, all git-ignored: `tools/` (Java, Maven, Ollama), `models/` (OCR and translation
  models), `libraries/` (Maven downloads), `data/` (saved results, settings, logs, temporary files)
- No installers, no Homebrew, nothing in /Applications, no login items, no changes to shell profiles
- Maven: `-Dmaven.repo.local=<project>/libraries`, never `~/.m2`
- Ollama: the standalone `ollama-darwin.tgz`, not the Mac app. Start it with `HOME` and `OLLAMA_MODELS` pointing
  inside the project so it doesn't create `~/.ollama`. The app starts it and stops it on exit.
- JavaFX: `-Djavafx.cachedir` inside `data/` (default is `~/.openjfx`). Java, SQLite and ONNX Runtime temporary
  files: `-Djava.io.tmpdir` and `-Dorg.sqlite.tmpdir` inside `data/`
- The packaged app is built in this folder and keeps its data here
- Verify after setup and after each stage: compare the home folder and ~/Library before and after, and tell the
  user about anything found outside the project

## Cost
Only free tools and local models. No paid APIs or cloud models. Tell the user before adding anything that could
cost money.

## Features
- Detect text, group it by speech bubble, keep the correct reading order (left-to-right, right-to-left or
  vertical scroll)
- Translate a whole page at once, with an editable glossary for character names
- Original page with numbered markers, English in a side panel, linked highlighting
- Toggle to overlay English on the bubbles
- Edit translations, redraw text boxes, retry a page
- Save results so unchanged pages aren't processed again

## UI
Clean and easy to use: drag and drop, thumbnails, arrow key navigation, zoom, fit to width, dark mode, progress
bar and clear error messages. The window must never freeze.

## How to work
1. Check the computer, then show a plan and the download list. Wait for approval.
2. Test OCR on comic pages the user gives. Check whether RapidOCR-Java is suitable.
3. If Java OCR stays poor after reasonable fixes, explain why and ask before adding a local Python OCR service.
4. Compare two translation models on the same pages and let the user choose.
5. Build the reading view, batch processing, then packaging.

After each stage: run tests, tell the user how to try it, and wait for feedback. Keep a README with setup and
usage steps.

## The user's computer (checked 2026-12-25)
- macOS 14.4, Apple M2 (arm64, 8 CPU cores, 10 GPU cores, Metal 3), 16 GB memory, about 102 GB free disk
- Installed: git, Homebrew 4.3.10, Command Line Tools, Java 17.0.10 **x86_64 (Intel build)**
- Java 21, Maven and Ollama are installed only inside this project, not system-wide
- The project path contains a space, so always quote paths in scripts

## Progress
- [x] Stage 1a: computer checked, requirements saved
- [x] Stage 1b: plan and download list approved by the user
- [x] Stage 1c: tools installed and verified (`scripts/setup.sh`, `scripts/check.sh`: 8 tests and both models pass)
- [x] Stage 2: OCR test. The user chose PP-OCRv6 used directly (`PaddleOcr`); no Python service needed.
  8 drawn sample pages: 99.8% (RapidOCR-Java: 90.1%, so it was removed). 8 real Pepper&Carrot pages: all 30 lines
  of bubble dialogue found, one character read as a variant form; 8 of 11 sound effects found.
  Not yet tested: real pages with vertical or Traditional text.
- [x] Stage 3: translation models compared. The user chose Qwen 3.5; TranslateGemma stays installed
- [x] Stage 4: reading view built. The user said it is fine for now
- [x] Stage 5: whole comic translated in the background while reading; 41 tests pass. The user tried it on a 41-page comic
  and said it looks good
- [x] Stage 6: `Comic Translator.app` built and opened with the real models
- [x] Stage 7: standalone app and website published. Waiting for a try on another Mac

## Installed setup (approved and installed 2026-12-25)
- Temurin JDK 21.0.13.1+2 (aarch64) and Maven 3.9.16, kept in `tools/` (no password; the existing Java 17 is untouched)
- JavaFX 21.0.13 (the 21 line matches Java 21), ONNX Runtime 1.32.0, PDFBox 3.0.8, sqlite-jdbc 3.55.0.0,
  TwelveMonkeys imageio-webp 3.15.3
- OCR: PaddlePaddle's official `PP-OCRv6_medium_det_onnx` and `PP-OCRv6_medium_rec_onnx` (Hugging Face, Apache-2.0)
- Ollama 0.40.26 standalone `ollama-darwin.tgz`, 199 MB (needs macOS 14+), local use only: no sign-in, no cloud models
- Translation models to compare: `qwen3.5:9b-q4_K_M` (Apache-2.0; always use this full name,
  because plain `qwen3.5:9b` makes Ollama fetch a larger 7.6 GB Mac-specific build) and `translategemma:4b` (Gemma terms).
  `translategemma:12b` is 8.1 GB, which is tight on 16 GB of memory.
- RapidOCR-Java was tested in stage 2 and removed

## Lessons learned
- Read the OCR character list (`models/ocr/rec/inference.yml`) without stripping lines. One entry is a wide blank
  (U+3000); losing it shifts every later character by one. Index 0 is the CTC blank.
- `scripts/env.sh` only works in bash. The default Mac shell is zsh, so use `bash -c 'source scripts/env.sh; ...'`.
- Interrupting an Ollama download can leave an empty `-partial-N` file that blocks resuming. `setup.sh` repairs it.

## Text reading (stage 2)
- `src/main/java/comictranslator/ocr`: `OcrEngine` (swappable), `PaddleOcr` (finds lines, then reads each one),
  `RotatedBox`, `TextLine`. About 1 to 1.5 s per page.
- The finder works at 1280 px on the longest side. 1600 and 2240 were slower and missed more sound effects.
- `scripts/read-pages.sh [folder]` reads a folder of pages and saves numbered copies in `data/test-pages/results`.
  `TryOcrSettings` (test code) compares settings on real and sample pages.
- Known weak spots: faint or stylised sound effects; drawings sometimes read as a character (a gear as 中);
  English signs in the art are read too. For translation, skip lines without Chinese. The user can fix the rest by hand
  (edit, redraw box).
- Real test pages: `data/test-pages/pepper-carrot`, Pepper&Carrot by David Revoy, CC BY 4.0 (confirmed on
  peppercarrot.com/en/license). Keep CREDIT.txt with them.

## VS Code and ~/.m2 (solved 2026-12-25)
VS Code's Red Hat Java extension imports `pom.xml` and used to rebuild `~/.m2` outside the project. `scripts/env.sh` now
writes `.vscode/settings.json` and `data/maven-settings.xml`, which point it at `libraries/`. Tested by changing `pom.xml`
with VS Code running. Still recheck `~/.m2`, `~/.ollama` and `~/.openjfx` after each stage.

## Translation (stage 3)
- `page/`: `BubbleGrouper` joins lines into bubbles and orders them (`ReadingOrder`). `translate/`: `Translator`
  (swappable) and `OllamaTranslator` (whole page in one request, glossary, asks again for skipped bubbles).
- `scripts/compare-models.sh` (about 3 minutes) writes `data/translation-comparison.html`.
- 14 pages, same text: `qwen3.5:9b-q4_K_M` averages 7.8 s per page, `translategemma:4b` 1.8 s.
  Qwen is more natural and accurate. TranslateGemma lost details (dropped "black" from 黑龍, garbled the clothes and hat
  line, 噗嗵 became "Ptooey!"). Qwen misread one question as a statement. Both followed the glossary.
- **The user chose Qwen** (`LocalPageWorker.MODEL`).
- Single-character sound effects (呼) and misread drawings (中) translate badly with both models.

## Reading window (stage 4)
- Start: `Open Comic Translator.command` or `scripts/run.sh [comic]`. `Main` sets the folders, `ReaderApp` builds the window.
- `app/Reader` (controller), `PageView` (page, markers, overlay, zoom, box drawing), `TextPanel` (cards and editing),
  `GlossaryDialog`. `book/Books` opens files, `store/Store` is SQLite (`data/comics.db`: pages, glossary, settings).
- Slow work goes through `PageWorker` on background threads. `Reader.visit` changes with each page, so late results are
  saved but not shown. `LocalPageWorker` uses PaddleOCR and `OllamaServer`, which starts and stops our Ollama.
- Saved pages are keyed by the image's contents, not its name. The glossary is shared by all comics.
- Tests drive the real window off screen with a pretend worker (`ReaderTest`) and fail on hidden JavaFX errors.
  `Pictures` (test code) opens the real app and saves pictures in `data/test-pages/results/window`. Look at them after
  visual changes.
- Window text colours in `reader.css` override `setTextFill`; use `setStyle` for exceptions.
- Whole comic (stage 5): `Reader.continueAhead` translates one page at a time on the same `working` thread. The page on
  screen goes first (`pageWaiting`), then the pages after it, then back to the start. The "Translate whole comic" button
  (setting `ahead`, on by default) pauses it after the current page. Pages that can't be opened are skipped.
- Qwen can repeat itself without end on drawn-out sounds, which held up a whole comic for over 2 minutes. `OllamaTranslator` now
  shortens repeats, and limits the reply to the amount of text on the page. Keep those limits when changing the prompt.
- `Reader.countSaved` counts earlier translations when a comic opens, using `Book.key` (no picture decoding).
- Speed (2026-12-25): about 80% of the time is Qwen writing, at 16 word pieces per second. That is close to the M2's limit
  (memory speed), so the way to be faster is to write less. The reply is now `{"1": "...", "2": "..."}`, and `Reader.readAhead`
  reads the next page's text during a translation. The 14 test pages went from 125 s to 58 s, with equally good translations.
  When timing, make sure the user's open app isn't translating: it shares the same Ollama.
- Several comics (2026-12-26): `Books.comics` splits what was opened into comics (loose images together are one). `Reader.comics`
  is the list and `place` the one being read. With it finished, `translateLater` opens the next unfinished one (`Later`) and
  translates it. On the last page an offer appears; right arrow or Space goes on. The list isn't remembered after closing.
- Translator choice: `PageWorker.translators` lists the installed models, shown only if there are two or more. Saved pages stay
  until Retry page. The public app has only Qwen, so the box is hidden there.
- The user asked for lighter testing: a few short tests per change, no long extra runs.

## Mac app (stage 6)
- `scripts/package.sh` (about 15 s, also the last step of `setup.sh`) builds `Comic Translator.app` with jpackage, in the
  project folder and git-ignored. Run it again after code changes. It has its own Java but uses `tools/`, `models/` and
  `data/` next to it, found from the app's own location, so the project folder can be moved.
- macOS keeps caches, settings and window positions in `~/Library` for every app with an identifier. The starter
  `Contents/MacOS/start` sets `CFFIXED_USER_HOME` and `HOME` to `data/home` to stop that. The Open window's
  settings still go to `~/Library/Preferences/comictranslator.app.plist`, so `Main` removes that file when the app closes.
- The app is signed only for local use. It isn't notarised, so share the project, not the app.
- Icon: `src/main/icon/icon.icns`. Java errors go to `data/logs/app.log`.

## Version for other people (published 2026-12-25)
- Website: https://s3878023.github.io/OCR-Local-application/. Release v1.0.0 holds the DMG. The repository must stay public,
  or the website and download stop working. Pushing to `main` updates the website.
- The faster version (2026-12-26) is in the code and the user's own app, but the website still offers 1.0.0, by the user's choice.
- For a new version: run `scripts/release.sh <version>`, then the user drags the DMG onto GitHub's new release page (it is
  too big for the browser tool, and `gh` isn't installed). Keep the file name `Comic-Translator.dmg`.
- Not tested yet: a full 6.6 GB download, "Open Anyway" on another Mac, macOS 15 or later, 8 GB Macs.
- The user wants people without coding knowledge to visit a website, press Download and start. Free version: no Apple
  Developer account, so users approve the app once under Privacy & Security.
- `scripts/release.sh [version]` (about 25 s) builds `release/Comic-Translator.dmg` (269 MB, git-ignored). It holds its own
  Java, text-reading models and Ollama (without the MLX parts, which this model doesn't use). To publish, attach the DMG to a
  GitHub release: the website links to `releases/latest/download/Comic-Translator.dmg`.
- `app/Folders` decides where files are. The standalone app keeps models and translations in `~/Comic Translator` and uses
  port 11536; the project version uses 11535. For tests, set `COMIC_TRANSLATOR_FOLDER`.
- `WelcomeView` downloads Qwen (6.6 GB) on first use through Ollama. `OLLAMA_NOPRUNE` is needed: without it Ollama deletes the
  finished parts of a stopped download when it starts. `repairDownloads` rewrites empty progress files.
- When testing with copied model files, never start Ollama without `OLLAMA_NOPRUNE`: it deletes them and downloads again.
- Website: `docs/` (plain HTML, for GitHub Pages from `main`, folder `/docs`). `docs/config.js` holds the support link and the
  AdSense numbers; empty means hidden. The app's support button uses `Project.SUPPORT_URL`.
- No ads inside the app: AdSense forbids it, and the app is private and offline.
- `THIRD-PARTY.md` lists the licences of everything in the download. TranslateGemma isn't included.

## Language packs (step 1 built, steps 2 and 3 proposed)
The user wants people to be able to download whichever language they want from inside the app.
- Qwen already covers the languages, so a pack is only a small text-reading model (8 to 13 MB, PaddlePaddle on Hugging
  Face, Apache-2.0) plus settings. PP-OCRv6, already installed, knows Chinese, Japanese and most Latin alphabets, but
  not Korean, Russian, Thai, Arabic, Hindi or full Vietnamese.
- Packs are data from a fixed list in the app (name, files, size, SHA-256, reading order, how lines join), never code
  and never from an address the user types. Show size and source, and download only after a click. Files go in
  `models/languages/`. Installed packs work offline and can be removed.
- Step 1 is **built** (requested 2026-12-25): "Comic is in" and "Translate to" menus above the translations, with no downloads.
  `page/Language` lists what can be read and written, `Languages` is a pair. Each comic remembers its pair
  (setting `languages:<path>`). Saved pages of other pairs have `|ja>vi` after the key; Chinese to English keeps the plain
  key. The `name` table holds one glossary per pair (the old `glossary` table is moved into it).
  `chinese`/`english` in `PageText.Item` mean original/translation, because the names are part of the saved data.
  Tried with the real models: Japanese and French to English, English and Chinese to Vietnamese. Real comic pages in
  languages other than Chinese are untested.
- Step 2: Languages window (download with progress, cancel, checksum, remove), with Korean as the first pack.
- Step 3: more packs, each tested on sample pages before it is listed. Arabic last: right-to-left lettering.
- Reading Vietnamese comics has no suitable official model yet: PP-OCRv6 and the `latin` pack both lack most accented
  Vietnamese letters (checked). Translating into Vietnamese doesn't need one.
