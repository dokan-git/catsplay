# CatPlay – androidos macskajáték

Natív Android (Kotlin, Canvas, egyedi `View`), fekvő tájolású, offline játék: a kijelzőn élő módon viselkedő préda mozog, a macska pedig a mancsával elkaphatja. Külső játékmotor, képek és futásidejű függőségek nélkül.

**0.2 – mi változott az MVP-hez képest, és miért:** az első változat egyetlen, állandóan egyforma egeret mutatott. A kutatás szerint ez gyorsan unalmassá válik, ezért a játék most változatosabb, és a macska teljes vadászszekvenciáját (lesés → hajsza → ugrás → elkapás) támogatja. Lásd [Kutatási háttér](#kutatási-háttér).

## Buildelés

Követelmények: JDK 17+, Android SDK (platform 35). Android Studióban a projekt megnyitása elég.

```bash
./gradlew testDebugUnitTest     # egységtesztek
./gradlew assembleDebug         # debug APK
# eredmény: app/build/outputs/apk/debug/app-debug.apk
```

A GitHub Actions munkafolyamat (`.github/workflows/android.yml`) minden pushra lefuttatja a teszteket, és feltölti a debug APK-t artifactként. A debug APK rögzített (nyilvános) debug-kulccsal van aláírva (`app/debug.keystore`), ezért az újabb verzió simán ráfrissíthető a régire (a 0.1 még véletlen kulccsal készült: azt egyszer el kell távolítani).

## Telepítés

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Vagy másold át az APK-t a telefonra/tabletre, és engedélyezd az ismeretlen forrásból való telepítést. minSdk 24 (Android 7.0).

## Használat

- **Kezdőképernyő:** Játék indítása; sebesség (lassú / közepes / gyors); préda (**Vegyes** / Egér / Rovar / Hal); hang be/ki (alapból ki).
- **Játék közben:** teljes képernyő, nincs látható menü vagy gomb. A képernyő bekapcsolva marad; háttérbe kerüléskor a játék (és a játékidő) megáll.
- **Kilépés a gazdinak:** a **bal felső sarok** hosszú érintése (1,5 mp), vagy az Android vissza művelete.
- **Játékidő:** alapból 5 perc. Lejártakor a préda lelassul, és a játék az **első sikeres elkapással** ér véget (legfeljebb 30 mp-et vár), hogy a macska jó élménnyel fejezze be.
- **Eredmény:** játékidő, elkapások, érintések, kedvenc préda, és javaslat a valódi játékkal/jutalommal való lezárásra.

## A játék elemei

**Három préda, eltérő mozgással és megjelenéssel** (`PreyKind`):

| Préda | Mozgás | Háttér |
|---|---|---|
| Egér | futás–megállás–hirtelen megindulás, menekülés, takarás alá bújás | kékeszöld |
| Rovar | kicsi, nagyon fürge, szaggatott: rövid száguldások, hosszabb dermedések | sötét okker |
| Hal | nagyobb, lassú, simán kanyargó úszás | vízkék |

**Vegyes módban** a préda 60–90 másodpercenként másikra vált (mindig más fajtára, mint az előző), új háttérrel és új takarásokkal. A váltás úgy történik, hogy a préda elbújik, és már új fajtaként tér vissza. A háttér lassan úszik át.

**A vadászat szakaszai:**
- *Keresés / lesés:* a préda alkalmanként **takarás** (levélkupac / tavirózsalevél) alá bújik, ott mozogva dudorként látszik, majd váratlanul kiugrik; a dudorra is lehet "ugrani". A szélen **kikukucskál** (csak az orra látszik), és vagy bevágtat, vagy visszahúzódik.
- *Hajsza:* közeli mellényúlás után (részben véletlenül) elmenekül.
- *Elkapás:* a préda vergődik, halványodik, lágy gyűrű jelenik meg, halk hang szól; kis szünet után máshol bukkan fel. A találati terület nagyobb a látható alaknál; több ujj egyszerre sem számít több elkapásnak.
- Minden érintésre lágy hullám jelenik meg (azonnali visszajelzés a mellényúlásnál is).

**Egyszerű alkalmazkodás** (szabályalapú, nem mesterséges intelligencia; a hatásosságuk hipotézis, valódi macskákon vizsgálandó):
- *Unalom:* ha 25 mp-ig nincs érintés, a játék prédát vált (vegyes módban) vagy meglepetést okoz (a préda kiszalad és kikukucskálva tér vissza).
- *Frusztráció ellen:* 10 sikertelen érintés után 20 mp-ig nagyobb a találati sugár és ritkább a menekülés.
- *Érdeklődés tanulása:* a játék méri az érintések számát fajtánként, és (mozgóátlaggal, a készüléken tárolva) a vegyes módban gyakrabban választja a kedvelt fajtát. Az újdonság így is megmarad: sosem jön ugyanaz kétszer egymás után.

## Hangolható paraméterek

Mind egy helyen: [`GameConfig.kt`](app/src/main/java/hu/catplay/game/GameConfig.kt). A hosszúság- és sebességértékek a képernyő rövidebb oldalához viszonyítottak, ezért minden képernyőméreten arányosak. A fajták eltéréseit az alapértékhez viszonyított arányokkal a [`PreyKind.kt`](app/src/main/java/hu/catplay/game/PreyKind.kt) `forKind` függvénye adja.

| Paraméter(ek) | Jelentés |
|---|---|
| `gameDurationSec`, `finaleGraceSec`, `finaleSpeedFactor` | játékidő (300 mp); a végső elkapásra várakozás (30 mp; 0 = nincs) és a lassítás |
| `Speed` (SLOW 0,6 / MEDIUM 1,0 / FAST 1,5) | sebességszorzó |
| `bodyLength`, `hitRadius`, `fleeTriggerRadius` | méret, találati sugár, a "közeli mellényúlás" sugara |
| `walkSpeedMin/Max`, `burstSpeed`, `fleeSpeed`, `hideSpeed`, `accel`, `brake`, `turnRate` | mozgás |
| `runMin/Max`, `pauseMin/Max` | futás- és megállásidők |
| `fleeChance`, `fleeMin/Max`, `fleeCooldown` | menekülés |
| `caughtDuration`, `waitMin/Max`, `respawnMinDistance`, `fadeInDuration` | elkapás és újramegjelenés |
| `hideChance`, `hideFirstMin/Max`, `hideCooldownMin/Max`, `awayMin/Max` | rejtőzés a szélen |
| `coverCount`, `coverRadius`, `coverChance`, `coverCooldownMin/Max`, `underMin/Max` | takarás alá bújás |
| `peekChance`, `peekMin/Max`, `peekRetreatChance` | kikukucskálás |
| `rotateMin/Max`, `boredomSec`, `assistTouches`, `assistSeconds`, `assistHitBoost`, `assistFleeFactor` | váltás és alkalmazkodás |
| `exitCornerSize`, `exitHoldMillis` | kilépő sarok mérete és tartási ideje |

## Felépítés

- `game/` – tiszta Kotlin, nem függ az Androidtól: `GameConfig`, `PreyKind` (fajták), `Prey` (állapotgép és mozgás), `GameSession` (játékidő, váltás, alkalmazkodás, statisztika).
- `GameView` – játékhurok (Choreographer, időalapú), érintéskezelés; `GameRenderer` – Canvas-rajz (három préda, takarások, témák).
- `MainActivity`, `GameActivity`, `ResultActivity` – képernyők; `SoundPlayer` – programból előállított halk hangok (opcionális).

## Tesztek

`app/src/test/java/hu/catplay/game/` (JUnit 4, 54 teszt): állapotváltások (futás, megállás és hirtelen megindulás, menekülés, rejtőzés, takarás alá bújás és kiugrás, kikukucskálás, elkapás és újramegjelenés, fajtaváltás), találatkezelés, időzítés (időalapú mozgás, játékidő, finálé), alkalmazkodás (váltás, unalom, segítség, statisztika, súlyozás), egy teljes szimulált játék.

## Kutatási háttér

- **Megszokás (habituáció):** állandó játékszerrel három alkalom után a játék szinte teljesen kialszik, egy kontrasztos új tárgy viszont erős, "visszapattanó" játékot vált ki (Southamptoni Egyetem, felnőtt macskák tárgyjátékáról szóló tanulmányok). → fajtaváltás, eltérő háttér, új takarások.
- **A vadászszekvencia és a lezárás:** a macska a keresés–lesés–hajsza–ugrás–elkapás teljes sorát várja; a hiányzó elkapás (pl. lézerpontnál) frusztráló, ezért sikeres elkapással kell zárni (International Cat Care; CFA). → takarás, kikukucskálás, lassított finálé.
- **Mozgás és látás:** a macska a mozgásra reagál, és a kék–sárga tartományt látja jól; a zsákmány szaggatottan, megtorpanva mozog. → szaggatott rovar, kék/sárga/szürke árnyalatok.
- A hang másodlagos, ezért halk és opcionális.

## Korlátok

- A játékot valódi eszközön és valódi macskán még **nem** próbáltuk ki; a mechanika hangolása a `GameConfig.kt` értékeivel várható. Az alkalmazkodás hatása hipotézis.
- A megjelenés és az érintésérzet eszközön ellenőrzendő.
- Játék csak felügyelettel, rövid (néhány perces) alkalmakkal; végül valódi játék vagy jutalom. Érdemes képernyővédő fóliát használni.
