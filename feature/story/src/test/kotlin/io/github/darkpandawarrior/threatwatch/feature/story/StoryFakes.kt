package io.github.darkpandawarrior.threatwatch.feature.story

import io.github.darkpandawarrior.threatwatch.core.domain.SubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.model.DataError
import io.github.darkpandawarrior.threatwatch.core.model.Outcome
import io.github.darkpandawarrior.threatwatch.core.model.Story
import io.github.darkpandawarrior.threatwatch.core.testing.FakeSubscriptionRepository
import io.github.darkpandawarrior.threatwatch.core.testing.story

/** The subscriptions a story screen reads: [fake] for the subscription itself, [result] for its match. */
internal class StorySubscriptions(
    val fake: FakeSubscriptionRepository = FakeSubscriptionRepository(),
) : SubscriptionRepository by fake {
    val calls = mutableListOf<Pair<String, String>>()
    var result: Outcome<Story> = Outcome.Failure(DataError.NotFound)

    override suspend fun match(
        id: String,
        key: String,
    ): Outcome<Story> {
        calls += id to key
        return result
    }
}

/** A made-up report of a realistic length, with every kind of name and one name too long for a line. */
internal fun inventedStory(): Story =
    story().copy(
        title = "Qilin affiliates hijack a hypervisor console to encrypt a freight company overnight",
        sectionLabel = "Incidents and Breaches",
        summary = "Affiliates moved from Windows encryptors to the hosts underneath them, so one console reached every server.",
        atAGlance =
            "Qilin affiliates used a stolen remote access account to reach a freight company's virtualisation console " +
                "and encrypted its servers overnight. Dispatch systems stayed offline for most of a day.",
        actorNames = listOf("Qilin"),
        malware = listOf("Qilin.B"),
        techniques = listOf("T1486", "T1078"),
        tools = listOf("Rclone"),
        vendors = listOf("Northwind Systems"),
        products = listOf("Northwind Virtual Console Enterprise Edition for Distributed Sites"),
        targetSectors = listOf("Transportation"),
        targetCountries = listOf("India", "Germany"),
    )
