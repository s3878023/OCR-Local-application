#!/bin/bash
# Double-click this file in Finder to open the app.
echo "Opening Comic Translator. Keep this window open while you read."
"$(dirname "$0")/scripts/run.sh" || { echo; echo "The app couldn't start. Details are in data/logs/app.log"; read -r -p "Press Return to close."; }
