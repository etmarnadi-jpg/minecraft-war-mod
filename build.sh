#!/bin/zsh
# Builds bedrockcontrols-2.0.0.jar (shield controls + war machines).
#  ./build.sh --stage    also copies it to staged/; war/install-when-closed.sh installs it the next time Ethan's game is closed
#  ./build.sh --install  copies it into the real mods folder NOW, but refuses while Ethan's game is running
set -e
cd "${0:A:h}"
MC=~/Library/Application\ Support/minecraft
CP="$MC/versions/26.3/26.3.jar:$(ls deps/modules/*.jar | tr '\n' ':')$(find "$MC/libraries" -name '*.jar' | tr '\n' ':')"
python3 tools/gen_assets.py
rm -rf out && mkdir -p out
javac --release 25 -cp "$CP" -d out $(find src -name '*.java')
cp -R res/. out/
jar cf bedrockcontrols-2.0.0.jar -C out .
echo "built bedrockcontrols-2.0.0.jar"
if [ "$1" = "--stage" ]; then
  mkdir -p staged && cp bedrockcontrols-2.0.0.jar staged/bedrockcontrols-2.0.0.jar && echo "staged (installs when the game is closed)"
fi
if [ "$1" = "--install" ]; then
  if pgrep -f "gameDir $HOME/Library/Application Support/minecraft( |$)" >/dev/null; then
    echo "Ethan's game is running: NOT installed. Use ./build.sh --stage (installs by itself when he closes it)"; exit 1
  fi
  rm -f "$MC/mods/bedrockcontrols-1.0.0.jar" "$MC/mods/bedrockcontrols-2.0.0.jar"
  cp bedrockcontrols-2.0.0.jar "$MC/mods/"
  [ -f "$MC/mods/fabric-api.jar" ] || cp deps/fabric-api.jar "$MC/mods/fabric-api-0.162.0+26.3.jar"
  echo "installed"
fi
