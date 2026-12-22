package io.github.darkpandawarrior.threatwatch.core.database

/**
 * Which backend what is kept on this phone came from: the configured base URL. Not the address a request goes to,
 * which for the in-process backend has a new port on every start.
 */
data class BackendId(val value: String)
