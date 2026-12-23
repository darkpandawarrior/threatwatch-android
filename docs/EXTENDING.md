# Extending ThreatWatch

```mermaid
graph LR
    app[":app routes and wiring"] --> feature[":feature:* screen and ViewModel"]
    app --> data[":core:data repositories"]
    app -. "fake flavor only" .-> fake[":core:network-fake server"]
    feature --> domain[":core:domain and :core:model"]
    data --> domain
    data --> network[":core:network Retrofit"]
    data --> db[":core:database Room"]
    fake --> network
```

Simplified: it leaves out the Lab screen (`:feature:debug`), which also uses `:core:data` and `:core:network`.
[Every module and arrow](ARCHITECTURE.md#module-graph) is in the architecture page.

1. A `:feature` module draws the screen, its ViewModel holds the state as a `StateFlow`; none of them knows about Room, and only `:feature:debug` knows about HTTP.
2. `:core:model` and `:core:domain` hold the types and the repository interfaces; they are plain Kotlin and depend on nothing above them.
3. `:core:data` implements those interfaces, turns wire objects into model types and keeps the Room copy.
4. `:core:network` describes the API with Retrofit. In the `fake` flavor, `:core:network-fake` answers from inside the app. Only `:app` sees every module and joins the screens.

For example, a tap on a section chip on Now goes `FeedScreen.kt`, `FeedViewModel.onSectionSelected`, `NewsRepositoryImpl`,
`FeedPagingSource`,
`ThreatWatchApi.getFeed`, `AuthInterceptor`, `FakeDispatcher.kt`, and comes back through `NewsDtos.kt`, `NewsMappers.kt` and `FeedViewModel.feed` to the list.

Each recipe was carried out once and its tests passed; the sizes are from that run, tests included. Finish with the whole test command in [AGENTS.md](../AGENTS.md#commands).

## Add a screen with a tab

A list of the sections that opens the filtered feed. 9 files, about 150 lines, most of them the screen and tests.

1. `FeedRoutes.kt`: the route.
   ```kotlin
   @Serializable data object SectionsRoute
   ```
2. A new file beside it, SectionsScreen.kt: SectionsViewModel, a `@HiltViewModel` whose `load()` puts
   `NewsRepository.sections()` into `state`, a `StateFlow` of the existing `SectionsState`; and a composable,
   SectionsDestination, that reads it with `collectAsStateWithLifecycle`, draws loading, failure with retry and the
   list, and puts `testTag("sections-list")` on the list. `:app` pads for its bottom bars only, so the list takes
   `Modifier.statusBarsPadding()`, or sits in a `Scaffold` with a `TopAppBar`. No test here notices if it does neither.
3. `app/src/main/res/values/strings.xml`: `nav_sections`. A screen title is a second string, in
   `feature/feed/src/main/res/values/strings.xml`, because a feature cannot read `:app` strings.
4. `AppRoot.kt`: the tab in `sectionsFor`, the destination in the `NavHost`, and the route in the `showAsk` list, or
   the screen has no Ask bar. A feature can't open another feature's screen, so it asks and `:app` navigates.
   ```kotlin
   add(TopLevel(SectionsRoute, SectionsRoute::class, R.string.nav_sections, Icons.AutoMirrored.Filled.List))
   composable<SectionsRoute> {
       SectionsDestination(onOpenSection = { key ->
           val picked = SubscriptionFilters(mapOf(FilterField.Categories to listOf(key)))
           navController.openFiltered(FeedFilters(entities = picked))
       })
   }
   ```
5. So the Ask sheet can go there too, add `Sections(R.string.nav_sections)` to `AskPlace` in `ask/AskCommands.kt` of
   `:app`. The compiler then asks for its branch in the `goTo` of `AppRoot.kt`:
   `AskPlace.Sections -> navController.navigateTopLevel(SectionsRoute)`.
6. Tests: raise the two tab counts in `DebugMenuTest`; write SectionsViewModelTest with `FakeNewsRepository`; write
   SectionsTabTest in `app/src/testFake`, extending `RealAppTest`, which taps the tab and waits for the tag, and so
   catches a missing destination or tag; and add the tab's name to `TABS` in `GraphWalkScaleTest`, or the random walk
   never taps it.

```
./gradlew :feature:feed:testDebugUnitTest --tests '*SectionsViewModelTest' :app:testFakeDebugUnitTest --tests '*SectionsTabTest' --tests '*DebugMenuTest'
```

For a module of its own instead: a `build.gradle.kts` holding `plugins { id("threatwatch.android.feature") }`, one line in
`settings.gradle.kts` and one in `app/build.gradle.kts`, its own route and state type, because it may not import the
feed's, and the new imports in `AppRoot.kt`.

## Add a filter to the feed

"Quick reads", stories of 3 minutes or less. 16 files, about 40 lines.

| In order | Change |
|---|---|
| `FeedFilters.kt` | `maxReadMinutes: Int? = null`, and count it in `activeCount` |
| `FeedFiltersCodec.kt` | the same field in the wire class, in `encode` and in `decode` |
| `FeedFilterSheet.kt`, its `strings.xml` | a chip in the sheet, and its removable chip in `activeFilters` |
| `ThreatWatchApi.kt` | `@Query("max_read_minutes")` on `getFeed` |
| `FeedPagingSource.kt` | pass it on in `feedCards` |
| `FakeDispatcher.kt` | read the parameter and filter on it, in `feed` |
| `Watch.kt`, `SubscriptionEditorScreen.kt`, `strings_editor.xml` | a `LeftOut` value, so the editor says a subscription drops the filter |
| `FakeThreatWatchApi.kt` | the new parameter, and one more `null` in the positional `getFeed` call in `getFeedExpanded` |

Tests: extend `FeedFiltersTest`, `FeedFiltersCodecTest`, `WatchTest`, `FeedFilterWireTest` and `FakeFeedTest`.

With only Quick reads on there is no Watch button, so the editor's message never shows and nothing says why
(`CannotWatchLine` speaks for a CVE only). The Ask bar does not learn the filter either; `Rules.kt` in `:core:domain`
would need it.

**Do not skip the count.** The plain feed comes from the saved copy while `FeedFilters.isEmpty`, so an uncounted filter is
ignored there and every existing test still passes. Add this to `FeedFiltersTest`:
```kotlin
assertEquals(1, FeedFilters(maxReadMinutes = 3).activeCount)
```

```
./gradlew :core:model:test :core:domain:test :core:data:testDebugUnitTest :core:network-fake:testDebugUnitTest \
  :feature:feed:testDebugUnitTest :feature:subscriptions:testDebugUnitTest
./gradlew :feature:feed:verifyRoborazziDebug
```

The second command fails on the filter sheet's picture, which is right. Look at it, then
`./gradlew :feature:feed:recordRoborazziDebug`.

The API method already has `source` and `has_actor`, so for those two the network and server rows are done.

## Add a field from the API to the card

The story's source on the feed card. 11 files, about 30 lines and a generated schema.

1. `NewsDtos.kt`: `val source: String? = null` on `StoryCardDto`.
2. `FakeDispatcher.kt`: send it from `cardDto`.
3. `Story.kt`: `val source: String = ""` on `StoryCard`, and copy it in `toCard`. The default spares every other caller.
4. `Entities.kt` and `ThreatWatchDatabase.kt`: a column with a default, and version 2 with an automatic migration.
   ```kotlin
   @ColumnInfo(defaultValue = "") val source: String = ""
   // version = 2, autoMigrations = [AutoMigration(from = 1, to = 2)]
   ```
   The build writes a schema file, 2.json, under `core/database/schemas`; commit it. Without the migration an installed app fails on its
   first read with "A migration from 1 to 2 was required but not found".
5. `NewsMappers.kt`, four places: `toCardDto`, `toEntity` and both `toModel` functions that build a `StoryCard`. Where
   the text comes off the wire, clean it like the others: `source.orEmpty().inReadingOrder()`.
6. `FeedStories.kt` in `:core:designsystem`: a `source` parameter with a default on `LeadStory` and `StoryRow`; then pass
   it from both calls in `FeedScreen.kt`. Alerts and a watch's matches use the same two and stay as they are.
7. Tests: one in `NewsMappersTest` that the value survives the saved copy, and `ModelTest` needs the new field.

```
./gradlew :core:model:test :core:data:testDebugUnitTest :core:database:testDebugUnitTest :feature:feed:testDebugUnitTest
```

The server sends ids such as `rss_feed`. The story screen's Source section gives that one a readable name
(`sourceName`); the card shows the id until it does the same.

## Add an endpoint with its repository call and state

Related stories under a story, with loading, failure and retry. 12 files, about 100 lines.

1. `ThreatWatchApi.kt`:
   ```kotlin
   @GET("cyber-news/{activity_key}/related")
   suspend fun getRelated(@Path("activity_key") activityKey: String): PageDto<StoryCardDto>
   ```
2. `FakeDispatcher.kt`: a line in `route` and a handler that pages other stories of the same section.
3. `Repositories.kt`: `suspend fun related(key: String): Outcome<List<StoryCard>>` on `NewsRepository`.
4. `NewsRepositoryImpl.kt`: nothing to bind, the class is already bound.
   ```kotlin
   override suspend fun related(key: String): Outcome<List<StoryCard>> =
       reporter.outcome("related", { api.getRelated(key) }) { page -> page.items.map { it.toModel() } }
   ```
5. `FakeNewsRepository.kt` and `FakeThreatWatchApi.kt`: the new function, or tests don't compile.
6. `StoryDetailViewModel.kt`: a sealed state (loading, loaded, failed), its `StateFlow`, and a load function that is also the retry.
7. `StoryDetailScreen.kt` and `strings.xml`: collect it with `collectAsStateWithLifecycle` and draw all three, apart from the story's own state.
8. Tests: the states in `StoryDetailViewModelTest`, and a call through Retrofit to the fake in `FakeBackendStackTest`,
   which is what catches a path spelt two ways. `MatchOpensStoryTest` lists the requests a matched story may make, so
   allow the new one there.

```
./gradlew :core:network-fake:testDebugUnitTest :core:data:testDebugUnitTest :feature:story:testDebugUnitTest :app:testFakeDebugUnitTest
```
