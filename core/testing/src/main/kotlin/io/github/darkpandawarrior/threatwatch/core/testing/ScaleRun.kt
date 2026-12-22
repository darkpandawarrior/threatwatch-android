package io.github.darkpandawarrior.threatwatch.core.testing

/**
 * The seed of one scale proof, printed so that a run can be repeated: `./gradlew scaleTest -Pscale.seed=N`.
 * Without that property every run uses [default].
 */
fun scaleSeed(
    name: String,
    default: Long,
): Long {
    val seed = System.getProperty("scale.seed")?.toLongOrNull() ?: default
    println("SCALE $name seed=$seed")
    return seed
}

/** One line of what a scale proof measured. */
fun scaleResult(
    name: String,
    result: String,
) = println("SCALE $name $result")
