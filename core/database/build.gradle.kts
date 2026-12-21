plugins {
    id("threatwatch.android.library")
    id("threatwatch.hilt")
    alias(libs.plugins.ksp)
}

// Room's schema JSON is committed: it is the record a future migration test (and a reviewer) diffs against.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // Entities and DAOs are this module's public surface, so Room and the Paging types they return are `api`.
    api(libs.androidx.room.runtime)
    api(libs.androidx.room.paging)
    api(libs.androidx.paging.common)
    api(libs.kotlinx.coroutines.core)
    "ksp"(libs.androidx.room.compiler)

    testImplementation(libs.robolectric)
}
