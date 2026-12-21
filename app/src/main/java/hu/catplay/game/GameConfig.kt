package hu.catplay.game

/** Sebességfokozatok: a mozgás- és gyorsulásértékek szorzói. */
enum class Speed(val factor: Float) {
    SLOW(0.6f),
    MEDIUM(1.0f),
    FAST(1.5f),
}

/**
 * A játék MINDEN hangolható paramétere egy helyen.
 *
 * Hosszúság- és sebességértékek a képernyő RÖVIDEBB oldalához (s) viszonyítva értendők,
 * így telefonon és tableten is arányos a játéktér. Sebesség: s/másodperc, gyorsulás: s/mp².
 * Az időértékek másodpercben vannak. A sebességek közepes fokozatra vonatkoznak,
 * a [speedFactor] (lásd [Speed]) szorozza őket.
 */
data class GameConfig(
    // ---- Játékidő és sebesség ----
    val gameDurationSec: Float = 300f,
    val speedFactor: Float = 1f,
    /** Egy fizikai lépés legnagyobb hossza; hosszabb képkockát a játék több lépésre bont. */
    val maxStep: Float = 0.04f,

    // ---- Méretek ----
    /** Az egér törzsének hossza (orrtól farokcsatlakozásig kb.). */
    val bodyLength: Float = 0.17f,
    /** Találati sugár; nagyobb kell legyen, mint a látható sugár (bodyLength / 2). */
    val hitRadius: Float = 0.12f,
    /** Ezen belül (de a találati sugáron kívül) egy érintés "közeli mellényúlás". */
    val fleeTriggerRadius: Float = 0.32f,

    // ---- Mozgás ----
    val walkSpeedMin: Float = 0.20f,
    val walkSpeedMax: Float = 0.48f,
    /** Hirtelen megindulás sebessége egy megállás után. */
    val burstSpeed: Float = 0.85f,
    val fleeSpeed: Float = 0.95f,
    val hideSpeed: Float = 0.45f,
    val accel: Float = 1.5f,
    /** Fékezés megálláskor. */
    val brake: Float = 4.0f,
    /** Fordulási sebesség (rad/s) futás közben. */
    val turnRate: Float = 3.0f,
    val fleeTurnRate: Float = 9.0f,
    /** Az irányváltások közötti idő. */
    val retargetMin: Float = 0.3f,
    val retargetMax: Float = 1.0f,
    /** Kis (finom) és nagy irányváltás legnagyobb szöge (rad). */
    val smallTurn: Float = 0.6f,
    val bigTurn: Float = 1.7f,
    val bigTurnChance: Float = 0.15f,
    /** A szélhez ennyire (s-ben) közel az egér a képernyő közepe felé fordul. */
    val edgeMargin: Float = 0.14f,

    // ---- Futás és megállás ----
    val runMin: Float = 1.0f,
    val runMax: Float = 3.5f,
    val pauseMin: Float = 0.4f,
    val pauseMax: Float = 1.8f,

    // ---- Menekülés ----
    /** Annak esélye, hogy egy közeli mellényúlás menekülést vált ki (nem minden!). */
    val fleeChance: Float = 0.65f,
    val fleeMin: Float = 0.5f,
    val fleeMax: Float = 1.0f,
    /** Menekülés után ennyi ideig nem menekül újra: addig elkapható. */
    val fleeCooldown: Float = 1.2f,
    /** Menekülés után ekkora eséllyel megdermed (megállás), különben fut tovább. */
    val freezeAfterFleeChance: Float = 0.5f,

    // ---- Elkapás ----
    val caughtDuration: Float = 0.9f,
    val waitMin: Float = 0.8f,
    val waitMax: Float = 2.0f,
    /** Az új megjelenési hely legalább ilyen messze legyen az elkapás helyétől (s-ben). */
    val respawnMinDistance: Float = 0.5f,
    val fadeInDuration: Float = 0.5f,

    // ---- Rejtőzés ----
    /** Futásszakasz végén ekkora eséllyel megy rejtőzni (ha a várakozás lejárt). */
    val hideChance: Float = 0.35f,
    val hideFirstMin: Float = 8f,
    val hideFirstMax: Float = 16f,
    val hideCooldownMin: Float = 15f,
    val hideCooldownMax: Float = 30f,
    val awayMin: Float = 3f,
    val awayMax: Float = 7f,
    val hideMaxDuration: Float = 8f,

    // ---- Takarás (levélkupac/hínár): lesés és "ugrás a dudorra" ----
    val coverCount: Int = 2,
    /** A takarás sugara (s-ben). */
    val coverRadius: Float = 0.16f,
    /** Futásszakasz végén ekkora eséllyel bújik takarás alá (ha a várakozás lejárt). */
    val coverChance: Float = 0.3f,
    val coverCooldownMin: Float = 6f,
    val coverCooldownMax: Float = 14f,
    val underMin: Float = 1.5f,
    val underMax: Float = 4.5f,

    // ---- Kikukucskálás a képernyő szélén ----
    /** Visszatéréskor ekkora eséllyel előbb csak kikukucskál, és esetleg visszahúzódik. */
    val peekChance: Float = 0.5f,
    val peekMin: Float = 0.8f,
    val peekMax: Float = 1.8f,
    val peekRetreatChance: Float = 0.4f,

    // ---- Változatosság és alkalmazkodás ----
    /** Vegyes módban ennyi időnként vált prédát (az újdonság ellensúlyozza a megszokást). */
    val rotateMin: Float = 60f,
    val rotateMax: Float = 90f,
    /** Ennyi érintés nélküli idő után a játék "unalmat" érzékel, és vált / meglepetést okoz. */
    val boredomSec: Float = 25f,
    /** Ennyi sikertelen érintés után a préda ideiglenesen könnyebben elkapható. */
    val assistTouches: Int = 10,
    val assistSeconds: Float = 20f,
    val assistHitBoost: Float = 1.25f,
    val assistFleeFactor: Float = 0.3f,

    // ---- Befejezés ----
    /** A játékidő lejárta után legfeljebb ennyit vár egy sikeres elkapásra, hogy a játék jó élménnyel záruljon (0 = nincs). */
    val finaleGraceSec: Float = 30f,
    val finaleSpeedFactor: Float = 0.7f,

    // ---- Ugráló mozgás (madár): 0 = nincs ----
    /** Egy ugrás (levegőben + földön) ideje másodpercben. */
    val hopPeriod: Float = 0f,
    /** Az ugrásciklus mekkora része a levegőben töltött idő. */
    val hopAirFraction: Float = 0.6f,

    // ---- Bújócska mód: szakaszos mozgás a rejtekhely felé ----
    /** Állás ideje két szakasz között. */
    val seekWaitMin: Float = 1f,
    val seekWaitMax: Float = 3f,
    /** Egy haladási szakasz hossza és sebessége (s/mp). */
    val seekMoveMin: Float = 0.5f,
    val seekMoveMax: Float = 1.2f,
    val seekSpeed: Float = 0.24f,
    /** Az irány véletlen kitérése (rad) a rejtekhely felé vezető úton. */
    val seekWobble: Float = 0.9f,
    /** Állás után ekkora eséllyel vált néhány másodpercre folyamatos, véletlen mozgásra. */
    val seekRunChance: Float = 0.2f,
    val seekRunMin: Float = 2f,
    val seekRunMax: Float = 4.5f,
    /** Állás közben ekkora eséllyel (egyszer) helyben mozog és lüktet. */
    val wiggleChance: Float = 0.7f,
    /** Megfogva ennyiszeresére nő, és remeg (a remegés az s-nek ennyiszerese). */
    val heldScale: Float = 1.4f,
    val heldShake: Float = 0.012f,

    // ---- Kilépés ----
    /** A bal felső sarok oldala (s-ben) és a hosszú érintés ideje. */
    val exitCornerSize: Float = 0.16f,
    val exitHoldMillis: Long = 1500L,
) {
    /** A látható alak sugara (s-ben). */
    val visibleRadius: Float get() = bodyLength * 0.5f

    fun validate() {
        require(gameDurationSec > 0f) { "gameDurationSec" }
        require(speedFactor > 0f) { "speedFactor" }
        require(maxStep > 0f) { "maxStep" }
        require(hitRadius > visibleRadius) { "a találati sugárnak nagyobbnak kell lennie a láthatónál" }
        require(fleeTriggerRadius > hitRadius) { "fleeTriggerRadius" }
        requireRange(walkSpeedMin, walkSpeedMax, "walkSpeed")
        requireRange(retargetMin, retargetMax, "retarget")
        requireRange(runMin, runMax, "run")
        requireRange(pauseMin, pauseMax, "pause")
        requireRange(fleeMin, fleeMax, "flee")
        requireRange(waitMin, waitMax, "wait")
        requireRange(hideFirstMin, hideFirstMax, "hideFirst")
        requireRange(hideCooldownMin, hideCooldownMax, "hideCooldown")
        requireRange(awayMin, awayMax, "away")
        for ((name, p) in listOf(
            "fleeChance" to fleeChance,
            "bigTurnChance" to bigTurnChance,
            "freezeAfterFleeChance" to freezeAfterFleeChance,
            "hideChance" to hideChance,
            "coverChance" to coverChance,
            "peekChance" to peekChance,
            "peekRetreatChance" to peekRetreatChance,
        )) require(p in 0f..1f) { name }
        requireRange(coverCooldownMin, coverCooldownMax, "coverCooldown")
        requireRange(underMin, underMax, "under")
        requireRange(peekMin, peekMax, "peek")
        requireRange(rotateMin, rotateMax, "rotate")
        requireRange(seekWaitMin, seekWaitMax, "seekWait")
        requireRange(seekMoveMin, seekMoveMax, "seekMove")
        requireRange(seekRunMin, seekRunMax, "seekRun")
        require(seekRunChance in 0f..1f && wiggleChance in 0f..1f) { "seek chances" }
        require(hopPeriod >= 0f && hopAirFraction in 0.1f..1f) { "hop" }
        require(finaleGraceSec >= 0f && finaleSpeedFactor > 0f) { "finale" }
    }

    private fun requireRange(min: Float, max: Float, name: String) {
        require(min >= 0f && min <= max) { "$name: min <= max szükséges" }
    }

    companion object {
        fun forSpeed(speed: Speed) = GameConfig(speedFactor = speed.factor)
    }
}
