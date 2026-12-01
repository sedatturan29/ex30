#!/bin/sh
# Android'e bağımlı olmayan Java sınıflarının testleri (javac + java)
set -e
D=$(mktemp -d); J=android-app/app/src/main/java/com/ex30/batarya
javac -encoding UTF-8 -d "$D" $J/UxState.java tests/java/UxStateTest.java
java -Dfile.encoding=UTF-8 -cp "$D" UxStateTest
