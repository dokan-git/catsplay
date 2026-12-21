# CatPlay – androidos macskajáték (MVP)

Natív Android (Kotlin, Canvas, egyedi `View`), fekvő tájolású, offline játék, amelyben egy felülnézeti virtuális egér mozog a kijelzőn. A cél a macska vadászösztönének felkeltése. Külső játékmotor, képek és futásidejű függőségek nélkül.

## Buildelés

Követelmények: JDK 17+, Android SDK (platform 35). Android Studióban a projekt megnyitása elég.

```bash
./gradlew testDebugUnitTest     # egységtesztek
./gradlew assembleDebug         # debug APK
# eredmény: app/build/outputs/apk/debug/app-debug.apk
```

A GitHub Actions munkafolyamat (`.github/workflows/android.yml`) minden pushra lefuttatja a teszteket, és feltölti a debug APK-t artifactként.

## Telepítés

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Vagy másold át az APK-t a telefonra/tabletre, és engedélyezd az ismeretlen forrásból való telepítést. minSdk 24 (Android 7.0).

## Használat

- **Kezdőképernyő:** Játék indítása, sebesség (lassú / közepes / gyors), hang be/ki (alapból ki).
- **Játék közben:** teljes képernyő, nincs látható menü vagy gomb. A képernyő bekapcsolva marad; háttérbe kerüléskor a játék (és a játékidő) megáll.
- **Kilépés a gazdinak:** a **bal felső sarok** hosszú érintése (1,5 mp), vagy az Android vissza művelete. Az eredményképernyő ilyenkor a ténylegesen eltelt játékidőt mutatja.
- **Játékidő:** alapból 5 perc, utána automatikusan véget ér. Az eredményképernyő a játékidőt, az elkapások számát és egy rövid javaslatot mutat a lezárásra (valódi játék vagy jutalom).

## Az egér viselkedése

Állapotgép (`game/Mouse.kt`), az időzítések részben véletlenszerűek:

| Állapot | Leírás |
|---|---|
| `RUN` | futás változó irányban és sebességgel, finom irányváltásokkal; a szélnél a közép felé fordul |
| `PAUSE` | rövid, változó hosszú megállás (körbenéz), majd hirtelen megindulás nagyobb sebességgel |
| `FLEE` | közeli, de sikertelen érintés után – csak részben véletlenül (`fleeChance`) – gyorsan távolodik az érintéstől; utána rövid védett idő, amíg elkapható |
| `CAUGHT` | találatkor kis összerezzenés, lágy gyűrű, halványodás |
| `WAIT` | rövid láthatatlan szünet, majd másik helyen, lassan erősödve jelenik meg |
| `HIDING` / `AWAY` | alkalmanként a legközelebbi szélhez fut, eltűnik, néhány másodperc múlva egy szélről visszatér |

A találati terület nagyobb a látható alaknál. Több ujj egyszerre: csak az újonnan letett ujj számít, és az első találat után az egér azonnal elkapott állapotba kerül, így egy elkapás csak egyszer számít.

## Hangolható paraméterek

Mind egy helyen: [`app/src/main/java/hu/catplay/game/GameConfig.kt`](app/src/main/java/hu/catplay/game/GameConfig.kt). A hosszúság- és sebességértékek a képernyő rövidebb oldalához viszonyítottak, ezért minden képernyőméreten arányosak.

| Paraméter(ek) | Jelentés |
|---|---|
| `gameDurationSec` | játékidő (300 mp) |
| `Speed` (SLOW 0,6 / MEDIUM 1,0 / FAST 1,5) | sebességszorzó (`speedFactor`) |
| `bodyLength`, `hitRadius`, `fleeTriggerRadius` | egér mérete, találati sugár, a "közeli mellényúlás" sugara |
| `walkSpeedMin/Max`, `burstSpeed`, `fleeSpeed`, `hideSpeed`, `accel`, `brake`, `turnRate` | mozgás |
| `retargetMin/Max`, `smallTurn`, `bigTurn`, `bigTurnChance`, `edgeMargin` | irányváltások |
| `runMin/Max`, `pauseMin/Max` | futás- és megállásidők |
| `fleeChance`, `fleeMin/Max`, `fleeCooldown`, `freezeAfterFleeChance` | menekülés |
| `caughtDuration`, `waitMin/Max`, `respawnMinDistance`, `fadeInDuration` | elkapás és újramegjelenés |
| `hideChance`, `hideFirstMin/Max`, `hideCooldownMin/Max`, `awayMin/Max` | rejtőzés |
| `exitCornerSize`, `exitHoldMillis` | kilépő sarok mérete és tartási ideje |

## Felépítés

- `game/` – tiszta Kotlin, nem függ az Androidtól: `GameConfig`, `Mouse` (állapotgép és mozgás), `GameSession` (játékidő, elkapások, érintés).
- `GameView` – játékhurok (Choreographer, időalapú), érintéskezelés; `GameRenderer` – Canvas-rajz.
- `MainActivity`, `GameActivity`, `ResultActivity` – képernyők; `SoundPlayer` – programból előállított halk csippanás (opcionális).

## Tesztek

`app/src/test/java/hu/catplay/game/` (JUnit 4, 29 teszt): állapotváltások (futás, megállás és hirtelen megindulás, menekülés, rejtőzés és visszatérés, elkapás és újramegjelenés), találatkezelés (találati sugár, mellényúlás, ismételt/többujjas érintés), időzítés (időalapú mozgás különböző képkockasebességnél, játékidő vége, sebességfokozatok), különböző képernyőméretek és forgatás.

## Korlátok

- Az első verziót valódi eszközön és valódi macskán még **nem** próbáltuk ki; a mechanika hangolása (sebesség, méret, szünetek, menekülési esély) ezután várható a `GameConfig.kt` értékeivel.
- Az egér megjelenése és az érintésérzet emulátoron/eszközön ellenőrzendő.
- Az Android-réteget (nézet, rajzolás, activity-k) a fejlesztői környezetben nem lehetett Gradle-lel lefordítani; ezt az első buildnél (helyben vagy GitHub Actionsben) kell megerősíteni.
