#!/usr/bin/env bash
# Démarre un vrai serveur Minecraft avec le mod : il lance l'auto-test (SelfTest.java), puis s'arrête.
set +e
mkdir -p run ci-out
echo "eula=true" > run/eula.txt
printf "online-mode=false\nspawn-protection=0\nmax-tick-time=-1\ndifficulty=normal\n" > run/server.properties
rm -f server.log
RAGDOLLWTF_SELFTEST=1 gradle runServer --args=nogui > server.log 2>&1 &
PID=$!
for i in $(seq 1 400); do
  sleep 1
  grep -qE "SELFTEST TERMIN|Crash report|Failed to start|BUILD FAILED" server.log 2>/dev/null && break
done
sleep 5
pkill -f "net.fabricmc.devlaunchinjector" ; pkill -f "KnotServer"; kill $PID 2>/dev/null
sleep 3
cp server.log ci-out/server.log
if grep -q "Done (" server.log && grep -q "SELFTEST TERMIN.*, 0 échecs" server.log; then echo "SERVEUR OK" > ci-out/SERVEUR.txt; else echo "SERVEUR KO" > ci-out/SERVEUR.txt; fi
grep -nE "SELFTEST|ERROR|WARN.*Ragdoll WTF|\(Ragdoll WTF\)|Exception|Couldn't parse|Tâche différée|Failed to|dimension" server.log | head -120 >> ci-out/SERVEUR.txt
cat ci-out/SERVEUR.txt
