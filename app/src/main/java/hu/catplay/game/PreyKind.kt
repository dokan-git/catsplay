package hu.catplay.game

import kotlin.math.min

/** A préda fajtája: eltérő mozgásmintával, mérettel és megjelenéssel (az újdonság tartja fenn az érdeklődést). */
enum class PreyKind { MOUSE, INSECT, FISH }

/** Játékmód: egyetlen préda, vagy "vegyes" (a játék időnként prédát vált). */
enum class PreyMode(val kinds: List<PreyKind>) {
    MIX(listOf(PreyKind.MOUSE, PreyKind.INSECT, PreyKind.FISH)),
    MOUSE(listOf(PreyKind.MOUSE)),
    INSECT(listOf(PreyKind.INSECT)),
    FISH(listOf(PreyKind.FISH)),
}

/** Takarás (levélkupac / hínár), amely alá a préda bújhat; a macska a mozgó dudort látja. */
data class Cover(val x: Float, val y: Float, val r: Float, val seed: Int)

/**
 * Az alap (egér) paraméterekből származtatott, fajtánként eltérő beállítások.
 * Az arányok az alapértékhez viszonyítottak, így a [GameConfig] egy helyen hangolható marad.
 */
fun GameConfig.forKind(kind: PreyKind): GameConfig = when (kind) {
    PreyKind.MOUSE -> this

    // Kicsi, nagyon fürge, szaggatott: rövid száguldások és hosszabb dermedések.
    PreyKind.INSECT -> copy(
        bodyLength = bodyLength * 0.6f,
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
}
