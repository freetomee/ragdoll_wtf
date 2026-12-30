#!/usr/bin/env bash
# Démarre le jeu (sans écran, rendu logiciel) dans le monde créé par le test serveur,
# fait trébucher le joueur sur tout et prend des captures d'écran (AutoTest.java).
set +e
mkdir -p run ci-out/captures
rm -rf run/saves && mkdir -p run/saves
if [ -d run/world ]; then cp -r run/world run/saves/test; fi
printf "onboardAccessibility:false\npauseOnLostFocus:false\nrenderDistance:6\nsimulationDistance:5\ntutorialStep:none\njoinedFirstServer:true\nskipMultiplayerWarning:true\noverrideWidth:960\noverrideHeight:540\nsoundDevice:\"\"\nfov:0.25\n" > run/options.txt
rm -f client.log
export LIBGL_ALWAYS_SOFTWARE=1
xvfb-run -a -s "-screen 0 960x540x24" timeout 1500 gradle runClient -Pautotest > client.log 2>&1
cp client.log ci-out/client.log
cp run/screenshots/*.png ci-out/captures/ 2>/dev/null
if grep -q "AUTOTEST TERMIN" client.log && ! grep -q "Erreur en dessinant\|AUTOTEST ÉCHEC" client.log; then echo "CLIENT OK" > ci-out/CLIENT.txt; else echo "CLIENT KO" > ci-out/CLIENT.txt; fi
grep -nE "AUTOTEST|ERROR|WARN.*Ragdoll WTF|Exception|Unable to|Erreur en dessinant" client.log | grep -v "Missing sound\|narrator\|flite\|OpenAL\|SoundSystem\|Realms" | head -150 >> ci-out/CLIENT.txt
ls ci-out/captures >> ci-out/CLIENT.txt
cat ci-out/CLIENT.txt
