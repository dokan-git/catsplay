package hu.catplay.game

import kotlin.math.min

/** A préda fajtája: eltérő mozgásmintával, mérettel és megjelenéssel (az újdonság tartja fenn az érdeklődést). */
enum class PreyKind { MOUSE, INSECT, FISH, BIRD }

/**
 * Játékstílus: vadászat (a préda menekül/bujkál), bújócska (szakaszosan a rejtekhely felé settenkedik; megfogva remeg),
 * vagy cica-TV (a préda nem kapható el: a macska nézi, vagy próbálkozik; a préda gyakrabban bújik és kukucskál).
 */
enum class PlayStyle { HUNT, HIDE, TV, TEST }

/** A cica-TV mód beállításai: hosszabb adás, gyakoribb szereplőváltás, bújás és kikukucskálás, finálé nélkül. */
fun GameConfig.tvMode(): GameConfig = copy(
    gameDurationSec = 1200f,
    finaleGraceSec = 0f,
    hideFirstMin = 4f,
    hideFirstMax = 8f,
    hideCooldownMin = 8f,
    hideCooldownMax = 16f,
    coverChance = 0.5f,
    coverCooldownMin = 4f,
    coverCooldownMax = 9f,
    peekChance = 0.7f,
    rotateMin = 35f,
    rotateMax = 55f,
    boredomSec = 90f,
)

/** Játékmód: egyetlen préda, vagy "vegyes" (a játék időnként prédát vált). */
enum class PreyMode(val kinds: List<PreyKind>) {
    MIX(listOf(PreyKind.MOUSE, PreyKind.INSECT, PreyKind.FISH, PreyKind.BIRD)),
    MOUSE(listOf(PreyKind.MOUSE)),
    INSECT(listOf(PreyKind.INSECT)),
    FISH(listOf(PreyKind.FISH)),
    BIRD(listOf(PreyKind.BIRD)),
}

/** Takarás (levélkupac / hínár), amely alá a préda bújhat; a macska a mozgó dudort látja. */
fun GameConfig.sized(scale: Float): GameConfig =
    if (scale == 1f) this else copy(
        bodyLength = bodyLength * scale,
        hitRadius = hitRadius * scale,
        fleeTriggerRadius = fleeTriggerRadius * scale,
    )

data class Cover(val x: Float, val y: Float, val r: Float, val seed: Int)

/**
 * Az alap (egér) paraméterekből származtatott, fajtánként eltérő beállítások.
 * Az arányok az alapértékhez viszonyítottak, így a [GameConfig] egy helyen hangolható marad.
 */
fun GameConfig.forKind(kind: PreyKind): GameConfig = when (kind) {
    PreyKind.MOUSE -> this

    // Kicsi, nagyon fürge, szaggatott: rövid száguldások és hosszabb dermedések.
    PreyKind.INSECT -> copy(
        // A legkisebb figura mérete az egér mérete: a rovar sem kisebb ennél (a nagyobbakat a [sized] adja).
        hitRadius = hitRadius * 0.85f,
        fleeTriggerRadius = fleeTriggerRadius * 0.9f,
        walkSpeedMin = walkSpeedMin * 1.4f,
        walkSpeedMax = walkSpeedMax * 1.5f,
        burstSpeed = burstSpeed * 1.3f,
        fleeSpeed = fleeSpeed * 1.25f,
        hideSpeed = hideSpeed * 1.2f,
        accel = accel * 3f,
        brake = brake * 2f,
        turnRate = turnRate * 3f,
        fleeTurnRate = fleeTurnRate * 1.4f,
        retargetMin = retargetMin * 0.4f,
        retargetMax = retargetMax * 0.4f,
        smallTurn = smallTurn * 1.6f,
        bigTurn = bigTurn * 1.4f,
        bigTurnChance = 0.3f,
        runMin = runMin * 0.25f,
        runMax = runMax * 0.25f,
        pauseMin = pauseMin * 0.75f,
        pauseMax = pauseMax * 1.5f,
        fleeChance = min(1f, fleeChance * 1.1f),
        hideChance = hideChance * 0.8f,
    )

    // Nagyobb, lassú, símán kanyargó úszás; kevés megállás.
    PreyKind.FISH -> copy(
        bodyLength = bodyLength * 1.3f,
        hitRadius = hitRadius * 1.3f,
        fleeTriggerRadius = fleeTriggerRadius * 1.15f,
        walkSpeedMin = walkSpeedMin * 0.6f,
        walkSpeedMax = walkSpeedMax * 0.65f,
        burstSpeed = burstSpeed * 0.9f,
        hideSpeed = hideSpeed * 0.8f,
        accel = accel * 0.8f,
        brake = brake * 0.35f,
        turnRate = turnRate * 0.55f,
        retargetMin = retargetMin * 2.5f,
        retargetMax = retargetMax * 2.2f,
        smallTurn = smallTurn * 0.8f,
        bigTurn = bigTurn * 0.7f,
        bigTurnChance = bigTurnChance * 0.5f,
        runMin = runMin * 3f,
        runMax = runMax * 2.4f,
        pauseMin = pauseMin * 0.4f,
        pauseMax = pauseMax * 0.35f,
        fleeChance = min(1f, fleeChance * 1.1f),
        hideChance = hideChance * 0.5f,
    )

    // Ugráló: rövid szökkenések (a hossz a hopPeriod-tól függ), közben megállások, gyors fejmozdulatok.
    PreyKind.BIRD -> copy(
        hitRadius = hitRadius * 1.05f,
        walkSpeedMin = walkSpeedMin * 0.9f,
        walkSpeedMax = walkSpeedMax * 0.95f,
        burstSpeed = burstSpeed * 1.1f,
        fleeSpeed = fleeSpeed * 1.1f,
        accel = accel * 2f,
        brake = brake * 2f,
        turnRate = turnRate * 1.8f,
        retargetMin = retargetMin * 0.7f,
        retargetMax = retargetMax * 0.7f,
        bigTurnChance = 0.25f,
        runMin = runMin * 0.6f,
        runMax = runMax * 0.6f,
        pauseMin = pauseMin * 0.6f,
        pauseMax = pauseMax * 0.9f,
        hopPeriod = 0.42f,
    )
}

/**
 * Teszt mód: a program felváltva, fajtánként egyet mutat (egér, rovar, hal, madár, majd újra), és közben méri a
 * cica reakcióját. Fajtánként 40 mp, két kör.
 */
fun GameConfig.testMode(): GameConfig = copy(
    gameDurationSec = 320f,
    finaleGraceSec = 0f,
    rotateMin = 40f,
    rotateMax = 40f,
    boredomSec = 1_000_000f,
)
