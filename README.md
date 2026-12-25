# Comic Translator

A Mac app that reads comics and shows the translation next to the original page. It was made for Chinese (Simplified and
Traditional) to English, and you can choose other languages too. It runs entirely on your own computer with free tools:
no accounts, no paid services, and your comics are never uploaded.

**Status: you can read comics while the whole book is translated in the background. It opens like any other Mac app.**

**Just want to use it?** [Get the app from the website](https://s3878023.github.io/OCR-Local-application/). It needs no
setup. The rest of this page is for installing it from the code.

- [What you need](#what-you-need)
- [Install it](#install-it)
- [Open the app](#open-the-app)
- [Use it](#use-it)
- [Move your translations to another Mac](#move-your-translations-to-another-mac)
- [If something goes wrong](#if-something-goes-wrong)
- [Update or remove it](#update-or-remove-it)
- [Install each part by hand](#install-each-part-by-hand)
- [Let an AI assistant install it for you](#let-an-ai-assistant-install-it-for-you)

## What you need

| | |
|---|---|
| **Mac** | Apple Silicon (M1 or newer). Intel Macs, Windows and Linux aren't supported |
| **macOS** | 14 (Sonoma) or newer |
| **Memory** | 16 GB recommended |
| **Free disk space** | About 15 GB |
| **Internet** | For the installation (about 10.6 GB) and the first time you open the app |

To check your Mac, open the Apple menu and choose **About This Mac**. **Chip** should say Apple M1 or newer.

## Install it

Open **Terminal** (press Cmd + Space, type `Terminal`, press Return). Copy these commands one at a time, and press
Return after each.

**1. Install Apple's Command Line Tools.** They include Git, which downloads the code. If a window opens, click
**Install** and wait for it to finish. If it says they are already installed, carry on.

```bash
xcode-select --install
```

**2. Download the code.** This creates a folder called `OCR-Local-application` in your home folder.

```bash
cd ~ && git clone https://github.com/s3878023/OCR-Local-application.git
```

**3. Go into the folder.**

```bash
cd ~/OCR-Local-application
```

**4. Download the tools and models.** This is about 10.6 GB, so it can take from several minutes to a few hours,
depending on your internet. Keep the Mac awake. If it stops, run the same command again and it continues.

```bash
./scripts/setup.sh
```

It has finished when you see `Setup finished`.

**5. Check that everything works.** The last lines should include `ALL CHECKS PASSED`.

```bash
./scripts/check.sh
```

## Open the app

In Finder, open the `OCR-Local-application` folder and double-click **Comic Translator**.

Keep the app in this folder, because it uses the `tools`, `models` and `data` folders next to it. To open it quickly,
drag it to the right side of the Dock (next to the Trash), or right-click it and choose **Make Alias**, then put the
alias anywhere you like. You can move or rename the whole project folder.

macOS may ask whether Comic Translator can access a folder such as Downloads. Choose **Allow** if your comics are there.

If the app doesn't open, start it from Terminal instead, which also shows errors while it is being prepared. **Open Comic
Translator.command** does the same thing:

```bash
~/OCR-Local-application/scripts/run.sh
```

## Use it

Drop one or more comics on the window, or choose **Open file** or **Open folder**. JPG, PNG, WEBP, CBZ, ZIP, PDF and folders of
images work. The first page takes about 20 seconds because the models have to load.

The page you're looking at is translated first. The app then carries on through the rest of the comic while you read,
and the bottom of the window shows how many pages are done. Every page is saved, so it appears at once next time. If you
close the app, it continues when you open the comic again.

| To do this | Do this |
|---|---|
| Turn the page | Left and right arrow keys, or click a page on the left |
| Move down the page | Down arrow or Space (Space at the bottom turns the page) |
| Zoom | Cmd + and Cmd −, or hold Cmd and scroll. **W** fits the width, **P** fits the whole page |
| Choose the languages | **Comic is in** and **Translate to**, at the top of the right panel. See below |
| Match a bubble to its translation | Click its number or its card |
| Show the translation on the bubbles | **Show on page**, or press **E** |
| Correct a translation | Click its card, then **Edit** |
| Fix misread text | **Edit**, correct the original text, then **Translate again** |
| Fix a wrong box | Click its card, then **Redraw box**, and drag around the text |
| Add text that was missed | **Add missed text**, and drag around it |
| Read several comics in a row | Drop them all at once, or open a folder of CBZ, ZIP or PDF files. The later ones are translated while you read. On the last page, press **→** or choose **Open next comic** |
| Switch between comics, or add more | The **Comics** menu above the small pages |
| Try another translator | The box next to **Translate whole comic** (shown if more than one is installed). New pages use it. **Retry page** redoes a page with it |
| Pause or continue the background translation | **Translate whole comic**. It's on by default, and uses more battery while it runs |
| Start a page again | **Retry page** |
| Fix the translation of a name | **Glossary**. It applies to pages translated from then on |
| Change the bubble order | **Bubble order**, on the right. Automatic suits most comics |
| Close the app | Cmd + Q. Everything is saved automatically |

### Languages

| | |
|---|---|
| **Comics it can read** | Chinese, Japanese, English, Spanish, French, German, Portuguese, Italian, Indonesian |
| **Languages it can translate to** | English, Vietnamese, Chinese (Simplified or Traditional), Japanese, Korean, Thai, Indonesian, Spanish, French, German, Portuguese, Italian, Russian, Hindi |

Nothing extra needs downloading. Each comic remembers its languages. When you change them, the comic is translated again,
and the earlier translation stays saved, so you can switch back at any time. Each pair of languages has its own glossary.
Chinese to English has been tested the most. Try a page or two before relying on another pair.

CBR files aren't supported: convert them to CBZ, or unpack them and open the folder.

## Move your translations to another Mac

GitHub holds only the code. Your translations, edits and glossary are in the `data` folder on your Mac.

1. Install the app on the new Mac, using the steps above.
2. Close the app on both Macs.
3. Copy every file in `data` whose name starts with `comics.db` into the `data` folder on the new Mac.
4. Copy your comics too. They can go anywhere, because translations are matched to the pictures, not their location.

Or copy the whole project folder with an external drive or AirDrop. It contains everything, so nothing needs installing.

## If something goes wrong

| Problem | What to do |
|---|---|
| `git: command not found` or a message about developer tools | Do step 1 again and wait until it has finished |
| `This setup is for Apple Silicon Macs only` | This Mac has an Intel chip, so the app can't run on it |
| Setup stops or says `FAILED` | Check your internet and free space, then run `./scripts/setup.sh` again |
| `CHECKSUM MISMATCH` | The download was damaged. Run `./scripts/setup.sh` again |
| `permission denied` when running a script | Run `chmod +x scripts/*.sh *.command` in the project folder, then try again |
| "Comic Translator can't find its files" | Move the app back into the project folder, or run `./scripts/setup.sh` if the other folders are missing |
| The app is missing or damaged | Run `./scripts/package.sh` to build it again (about 15 seconds) |
| The app doesn't open | Run `./scripts/check.sh`, then look in `data/logs/app.log` |
| "This page couldn't be translated" | Choose **Retry page**. If it keeps happening, look in `data/logs/ollama.log` |
| The Mac becomes very slow | Close other large apps. The translation model needs about 7 GB of memory |

## Update or remove it

**Update** to the newest version. Close the app first, then run this in the project folder:

```bash
git pull && ./scripts/setup.sh
```

**Remove** it: quit the app, drag the project folder to the Trash and empty the Trash. This also deletes your saved
translations. Nothing is installed anywhere else on your Mac, apart from Apple's Command Line Tools.

| Folder | What's in it |
|---|---|
| `tools` | Java, Maven and Ollama |
| `models` | Text-reading and translation models (about 10 GB) |
| `libraries` | Building blocks used by the app |
| `data` | Saved translations, settings, logs and temporary files |

## Install each part by hand

You only need this if `setup.sh` can't download something, for example on a restricted network. Download the file in a
browser, put it in place, then run `./scripts/setup.sh` again: it skips what is already there.

| Part | Size | Download | Where it goes |
|---|---|---|---|
| Java 21 (Temurin 21.0.13.1+2) | 200 MB | [Adoptium on GitHub](https://github.com/adoptium/temurin21-binaries/releases/tag/jdk-21.0.13.1%2B2): `OpenJDK21U-jdk_aarch64_mac_hotspot_21.0.13.1_2.tar.gz` | Unpack it. Rename the unpacked folder to `java` and put it in `tools`, so that `tools/java/Contents/Home` exists |
| Maven 3.9.16 | 9 MB | [Maven Central](https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.16/): `apache-maven-3.9.16-bin.tar.gz` | Unpack it. Rename the unpacked folder to `maven` and put it in `tools`, so that `tools/maven/bin` exists |
| Ollama 0.40.26 | 199 MB | [Ollama on GitHub](https://github.com/ollama/ollama/releases/tag/v0.40.26): `ollama-darwin.tgz` | Unpack it into `tools/ollama`, so that `tools/ollama/ollama` exists |
| Text finder (PP-OCRv6) | 62 MB | [PaddlePaddle on Hugging Face](https://huggingface.co/PaddlePaddle/PP-OCRv6_medium_det_onnx/tree/main): `inference.onnx` and `inference.yml` | `models/ocr/det` |
| Text reader (PP-OCRv6) | 77 MB | [PaddlePaddle on Hugging Face](https://huggingface.co/PaddlePaddle/PP-OCRv6_medium_rec_onnx/tree/main): `inference.onnx` and `inference.yml` | `models/ocr/rec` |

The rest can't be downloaded in a browser. `setup.sh` gets the app's libraries (about 100 MB) from Maven Central, two
tiny settings files from Hugging Face, and the translation models from Ollama: `qwen3.5:9b-q4_K_M` (6.6 GB, used by the app) and `translategemma:4b` (3.3 GB, only
for comparing).

If macOS blocks a file you downloaded in a browser, run this in the project folder. It removes the "downloaded from the
internet" mark from the `tools` folder only:

```bash
xattr -dr com.apple.quarantine tools
```

## For developers

`./scripts/read-pages.sh [folder]` prints the text found on a folder of pages, and `./scripts/compare-models.sh`
compares the two translation models. Both use test pages in `data/test-pages`, which aren't in Git. The tests used
*Pepper&Carrot* by David Revoy (www.peppercarrot.com), licensed under
[Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/). Requirements, decisions and progress
are in [CLAUDE.md](CLAUDE.md).

## Let an AI assistant install it for you

Use an assistant that can run commands on your Mac, such as Claude Code. A normal chat website can't install anything.
Open the assistant in the folder where you want the app, then copy and paste this whole message:

```text
Please install and start the Comic Translator app on this Mac. I'm not an expert, so explain things in plain language.

The code is here: https://github.com/s3878023/OCR-Local-application

1. Check this computer first: chip, macOS version, memory and free disk space. The app needs an Apple Silicon Mac (M1
   or newer), macOS 14 or newer, about 15 GB of free space and ideally 16 GB of memory. If it doesn't fit, stop and
   tell me why. Don't try to work around it.
2. If the code isn't here yet, download it with git clone. If Apple's Command Line Tools are missing, tell me exactly
   what to click to install them.
3. Read README.md and CLAUDE.md in the project folder. CLAUDE.md describes the computer the app was built on, so rely
   on your own checks for this one. Read scripts/setup.sh so you know what it does.
4. Before downloading, show me each item with its size and source, and wait for my OK. Use only the sources in
   setup.sh.
5. Run ./scripts/setup.sh. It downloads about 10.6 GB, so run it in the background and tell me how it is going. If it
   stops, find out why and run it again. It continues where it left off.
6. Run ./scripts/check.sh. Everything has to pass. If something fails, show me the error, fix the cause and check
   again. Don't skip a check.
7. Open "Comic Translator.app" in the project folder and make sure the app window appears. Then show me how to open my first comic.

Rules:
- Keep everything inside the project folder. Don't use Homebrew, don't install anything system-wide and don't change my
  shell settings.
- Use only free, local tools. No paid services, cloud models or accounts.
- Never ask me for a password in this chat. If macOS needs one, tell me where to type it.
- Ask me before deleting anything, changing the app's code, or uploading anything to GitHub.
- At the end, tell me what was installed, how much space it uses, how to open the app and how to remove it.
```
