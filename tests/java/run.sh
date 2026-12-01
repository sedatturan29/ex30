#!/bin/sh
# Android'e bağımlı olmayan Java sınıflarının testleri (javac + java)
set -e
D=$(mktemp -d); J=android-app/app/src/main/java/com/ex30/batarya
javac -encoding UTF-8 -d "$D" $J/UxState.java $J/CarStatus.java tests/java/*.java
for t in UxStateTest CarStatusTest; do java -Dfile.encoding=UTF-8 -cp "$D" $t; done
