# CatPlay – androidos macskajáték

Natív Android (Kotlin, Canvas, egyedi `View`), fekvő tájolású, offline játék: a kijelzőn élő módon viselkedő préda mozog, a macska pedig a mancsával elkaphatja. Külső játékmotor, képek és futásidejű függőségek nélkül.

**0.3 újdonságai:** egyszerre több figura (méretben, színben, fajtában eltérők; a legkisebb az alapméret), nincs üres képernyő, madár préda (színes tollak, ugráló mozgás), **Bújócska** játékmód (szakaszos settenkedés a rejtekhely felé; megfogva nagyobb lesz, remeg, a készülék rezeg; elengedve menekül), rejtekhely-alakú indítógomb és kamerafelvétel (kétszer gyorsan koppintva). Az APK fájlneve tartalmazza a verziót (`CatPlay-0.3.0-debug.apk`).

**0.2 – mi változott az MVP-hez képest, és miért:** az első változat egyetlen, állandóan egyforma egeret mutatott. A kutatás szerint ez gyorsan unalmassá válik, ezért a játék most változatosabb, és a macska teljes vadászszekvenciáját (lesés → hajsza → ugrás → elkapás) támogatja. Lásd [Kutatási háttér](#kutatási-háttér).

## Buildelés

Követelmények: JDK 17+, Android SDK (platform 35). Android Studióban a projekt megnyitása elég.

```bash
./gradlew testDebugUnitTest     # egységtesztek
./gradlew assembleDebug         # debug APK
# eredmény: app/build/outputs/apk/debug/app-debug.apk (a CI CatPlay-<verzió>-debug.apk néven teszi közzé)
```

A GitHub Actions munkafolyamat (`.github/workflows/android.yml`) minden pushra lefuttatja a teszteket, és feltölti a debug APK-t artifactként. A debug APK rögzített (nyilvános) debug-kulccsal van aláírva (`app/debug.keystore`), ezért az újabb verzió simán ráfrissíthető a régire (a 0.1 még véletlen kulccsal készült: azt egyszer el kell távolítani).

## Telepítés

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Vagy másold át az APK-t a telefonra/tabletre, és engedélyezd az ismeretlen forrásból való telepítést. minSdk 24 (Android 7.0).

## Használat

- **Kezdőképernyő:** az indítógomb egy rejtekhely. **Egy koppintás** felvétel nélkül indít, **két gyors koppintás** kamerafelvétellel (pulzáló piros gyűrű, REC-jelzés, felirat és rezgés jelzi; az első alkalommal a kamera-engedélyt kéri). Játékmód (**Vadászat** / **Bújócska**); préda (**Vegyes** / Egér / Rovar / Hal / Madár); sebesség; hang be/ki (alapból ki).
- **Kamerafelvétel:** játék közben az előlapi kamera (ennek hiányában a hátlapi) hang nélkül rögzíti a képet; háttérbe kerüléskor vagy a játék végén lezárul. Android 10-től a Filmek/CatPlay mappába kerül (látszik a galériában), korábbi rendszereken az `Android/data/hu.catplay/files/Movies` mappába. Az eredményképernyő jelzi a helyét.
- **Egyszerre több figura:** 3 figura látszik, a legkisebb az alapméret, a többi nagyobb, színük eltér, vegyes módban a fajtájuk is. Mindig marad látható figura (ha mind eltűnne, egy azonnal visszatér).
- **Játék közben:** teljes képernyő, nincs látható menü vagy gomb. A képernyő bekapcsolva marad; háttérbe kerüléskor a játék (és a játékidő) megáll.
- **Kilépés a gazdinak:** a **bal felső sarok** hosszú érintése (1,5 mp), vagy az Android vissza művelete.
- **Játékidő:** alapból 5 perc. Lejártakor a préda lelassul, és a játék az **első sikeres elkapással** ér véget (legfeljebb 30 mp-et vár), hogy a macska jó élménnyel fejezze be.
- **Eredmény:** játékidő, elkapások, érintések, kedvenc préda, és javaslat a valódi játékkal/jutalommal való lezárásra.

## A játék elemei

**Négy préda, eltérő mozgással és megjelenéssel** (`PreyKind`):

| Préda | Mozgás | Háttér |
|---|---|---|
| Egér | futás–megállás–hirtelen megindulás, menekülés, takarás alá bújás | kékeszöld |
| Rovar | kicsi, nagyon fürge, szaggatott: rövid száguldások, hosszabb dermedések | sötét okker |
| Hal | nagyobb, lassú, simán kanyargó úszás | vízkék |
| Madár | színes tollú; ugráló mozgás: szökkenések, közben megállás; szökkenéskor megnő, a szárnya kinyílik | zöld |

A rovar, madár és egér azonos alapméretű (a legkisebb), a hal nagyobb.

**Vegyes módban** a préda 60–90 másodpercenként másikra vált (mindig más fajtára, mint az előző), új háttérrel és új takarásokkal. A váltás úgy történik, hogy a préda elbújik, és már új fajtaként tér vissza. A háttér lassan úszik át.

**A vadászat szakaszai:**
- *Keresés / lesés:* a préda alkalmanként **takarás** (levélkupac / tavirózsalevél) alá bújik, ott mozogva dudorként látszik, majd váratlanul kiugrik; a dudorra is lehet "ugrani". A szélen **kikukucskál** (csak az orra látszik), és vagy bevágtat, vagy visszahúzódik.
- *Hajsza:* közeli mellényúlás után (részben véletlenül) elmenekül.
- *Elkapás:* a préda vergődik, halványodik, lágy gyűrű jelenik meg, halk hang szól; kis szünet után máshol bukkan fel. A találati terület nagyobb a látható alaknál; több ujj egyszerre sem számít több elkapásnak.
- Minden érintésre lágy hullám jelenik meg (azonnali visszajelzés a mellényúlásnál is).

**Bújócska játékmód** (`PlayStyle.HIDE`): a préda nem fut folyamatosan, hanem szakaszosan mozog: 1–3 mp-et áll (néha helyben mozog és lüktet), majd rövid szakaszon, kanyargós (véletlen irányeltérésű) úton halad a rejtekhely felé; időnként néhány másodpercre folyamatos, véletlen mozgásra vált. A rejtekhelyen elbújik, majd előbújik, és másikat keres. Ha megfogják, nagyobb lesz és remeg, a készülék rezeg, amíg az ujj lent van; elengedve menekülni próbál a legközelebbi rejtekhelyre. A játék végén az utolsó megfogott préda elengedésekor ér véget.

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
| `hopPeriod`, `hopAirFraction` | ugráló mozgás (madár) |
| `seekWaitMin/Max`, `seekMoveMin/Max`, `seekSpeed`, `seekWobble`, `seekRunChance`, `seekRunMin/Max`, `wiggleChance`, `heldScale`, `heldShake` | bújócska mód |
| `coverCount`, `coverRadius`, `coverChance`, `coverCooldownMin/Max`, `underMin/Max` | takarás alá bújás |
| `peekChance`, `peekMin/Max`, `peekRetreatChance` | kikukucskálás |
| `rotateMin/Max`, `boredomSec`, `assistTouches`, `assistSeconds`, `assistHitBoost`, `assistFleeFactor` | váltás és alkalmazkodás |
| `exitCornerSize`, `exitHoldMillis` | kilépő sarok mérete és tartási ideje |

## Felépítés

- `game/` – tiszta Kotlin, nem függ az Androidtól: `GameConfig`, `PreyKind` (fajták), `Prey` (állapotgép és mozgás), `GameSession` (játékidő, váltás, alkalmazkodás, statisztika).
- `Recorder` (kamerafelvétel), `Haptics` (rezgés), `HideoutButton` (indítógomb).
- `GameView` – játékhurok (Choreographer, időalapú), érintéskezelés; `GameRenderer` – Canvas-rajz (három préda, takarások, témák).
- `MainActivity`, `GameActivity`, `ResultActivity` – képernyők; `SoundPlayer` – programból előállított halk hangok (opcionális).

## Tesztek

`app/src/test/java/hu/catplay/game/` (JUnit 4, 76 teszt; köztük több figura, madár és bújócska): állapotváltások (futás, megállás és hirtelen megindulás, menekülés, rejtőzés, takarás alá bújás és kiugrás, kikukucskálás, elkapás és újramegjelenés, fajtaváltás), találatkezelés, időzítés (időalapú mozgás, játékidő, finálé), alkalmazkodás (váltás, unalom, segítség, statisztika, súlyozás), egy teljes szimulált játék.

## Kutatási háttér

- **Megszokás (habituáció):** állandó játékszerrel három alkalom után a játék szinte teljesen kialszik, egy kontrasztos új tárgy viszont erős, "visszapattanó" játékot vált ki (Southamptoni Egyetem, felnőtt macskák tárgyjátékáról szóló tanulmányok). → fajtaváltás, eltérő háttér, új takarások.
- **A vadászszekvencia és a lezárás:** a macska a keresés–lesés–hajsza–ugrás–elkapás teljes sorát várja; a hiányzó elkapás (pl. lézerpontnál) frusztráló, ezért sikeres elkapással kell zárni (International Cat Care; CFA). → takarás, kikukucskálás, lassított finálé.
- **Mozgás és látás:** a macska a mozgásra reagál, és a kék–sárga tartományt látja jól; a zsákmány szaggatottan, megtorpanva mozog. → szaggatott rovar, kék/sárga/szürke árnyalatok.
- A hang másodlagos, ezért halk és opcionális.

## Korlátok

- A játékot valódi eszközön és valódi macskán még **nem** próbáltuk ki; a mechanika hangolása a `GameConfig.kt` értékeivel várható. Az alkalmazkodás hatása hipotézis.
- A megjelenés, az érintésérzet, a rezgés és a kamerafelvétel (tájolás, kamera kiválasztása) eszközön ellenőrzendő: ezeket csak fordítás-ellenőrzés és a játéklogika tesztjei fedik, valódi készüléken nem próbáltuk ki.
- Játék csak felügyelettel, rövid (néhány perces) alkalmakkal; végül valódi játék vagy jutalom. Érdemes képernyővédő fóliát használni.


## 0.4.0 újdonságai

- **Videófelvétel újraírva** (Camera2 + MediaRecorder); a hibák oka látszik. Játék közben az oldalmenüből is indítható/leállítható.
- **Kompakt kezdőképernyő**, görgetés nélkül.
- **Cicaprofilok** (nem kötelező): név + fotó; a játékban az oldalmenüben a képre koppintva automatikusan vált.
- **Oldalmenü a játékban**: húzd be a jobb szélről; videó, cicaváltás, játék vége (hosszú nyomás).
- **Tanuló profil**: profilonként méri, melyik préda és milyen mozgás érdekes, a reakcióidőt és az elkapási arányt; ehhez igazítja a prédaválasztást és a tempót. (Hipotézis, valódi macskán még nem igazolt.)
- **Statisztika**: játékidő, elkapás, reakcióidő, kedvenc préda/mozgás, napszak, utolsó menetek.
- **Cica-TV mód**: a préda nem fogható el, a figyelem a lényeg; a gazdi 3 fokozatban értékeli, hogy lekötötte-e a cicát.
- Nem ellenőrzött valódi eszközön: videófelvétel, kezelőfelület érzete, az adaptáció hatása.

## 0.4.1

- Madárcsicsergés és egércincogás a hangok között (hang bekapcsolva: elkapáskor és időnként a látható prédánál).
- **Teszt mód**: fajtánként 40 mp (egér, rovar, hal, madár, két kör), egyszerre egy préda, hangolás nélkül; a végén fajtánkénti érintés, elkapás és reakcióidő.

## 0.5.0

- **Cica-TV külön képernyő** (fekvő): madáretető, erdei avar, kerti tó; kódból rajzolt állatok, CC0 hangfelvételek (lásd `app/src/main/assets/tv/snd/LICENCES.md`). Az egércincogás szintetizált.
- A macskajáték és a gazdi képernyői **álló tájolásúak**, görgetés nélkül.
- Az emberi menü **4 gyors koppintásra** (ugyanarra a helyre) jön elő: játékban alulról, TV-ben oldalról.
- Nem ellenőrzött valódi eszközön: hanglejátszás és sebesség a TV-ben, videófelvétel.
