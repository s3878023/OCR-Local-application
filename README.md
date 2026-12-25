# Comic Translator

A Mac app that reads Chinese comics and shows the English next to the original page. It runs entirely on your
computer with free tools. **Status: you can read and translate comics page by page. Whole-book translation and a normal Mac app come next.**

## Everything is in this folder
| Folder | What's in it |
|---|---|
| `tools` | Java, Maven and Ollama |
| `models` | Text-reading and translation models (about 10 GB) |
| `libraries` | Building blocks used by the app |
| `data` | Saved results, settings, logs and temporary files |

**To remove everything:** quit the app, drag this folder to the Trash and empty the Trash. This also deletes your
saved translations, so keep your original comics somewhere else.

## Open the app
Double-click **Open Comic Translator.command** in this folder. A small Terminal window opens too; leave it open while
you read. If macOS refuses to open the file, right-click it, choose **Open**, then **Open** again.

## Use it
Drop a comic on the window, or choose **Open file** or **Open folder**. Each page is translated when you open it and
saved, so it appears at once next time. The first page takes longer because the models have to load.

| To do this | Do this |
|---|---|
| Turn the page | Left and right arrow keys, or click a page on the left |
| Move down the page | Down arrow or Space (Space at the bottom turns the page) |
| Zoom | Cmd + and Cmd −, or hold Cmd and scroll. **W** fits the width, **P** fits the whole page |
| Match a bubble to its English | Click its number or its card |
| Show English on the bubbles | **Show English on page**, or press **E** |
| Correct a translation | Click its card, then **Edit** |
| Fix misread Chinese | **Edit**, correct the Chinese, then **Translate again** |
| Fix a wrong box | Click its card, then **Redraw box**, and drag around the text |
| Add text that was missed | **Add missed text**, and drag around it |
| Start a page again | **Retry page** |
| Fix the English for a name | **Glossary**. It applies to pages translated from then on |
| Change the bubble order | **Order**. Automatic suits most comics |

CBR files aren't supported: convert them to CBZ, or unpack them and open the folder.

## Setup
You need an Apple Silicon Mac with macOS 14 or newer, 16 GB of memory and about 15 GB of free space.
In a terminal opened in this folder:

```bash
./scripts/setup.sh
```

It downloads about 10.6 GB. If it is interrupted, run it again and it continues. Then check that everything works:

```bash
./scripts/check.sh
```

## Try the text reading
```bash
./scripts/read-pages.sh
```

This reads the 8 test pages, prints the Chinese text it finds and saves copies with numbered boxes in
`data/test-pages/results`. To use your own pages, add the folder's path in quotes after the command.

## Compare the translation models
```bash
./scripts/compare-models.sh
```

This takes about 3 minutes and writes `data/translation-comparison.html`. Double-click that file to open it.

The test pages are from *Pepper&Carrot* by David Revoy (www.peppercarrot.com), licensed under
[Creative Commons Attribution 4.0](https://creativecommons.org/licenses/by/4.0/). They are not included in Git.

## If you move this folder
Everything finds its own location, so moving or renaming the folder is fine. Quit the app first.
