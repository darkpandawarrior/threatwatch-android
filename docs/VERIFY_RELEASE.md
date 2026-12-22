# Check a release

You need the [GitHub CLI](https://cli.github.com) (signed in) and, for the signer, the Android SDK build tools. The
commands use tag `v1.0.0`; put your tag in its place.

```
gh release download v1.0.0 -R darkpandawarrior/threatwatch-android -D threatwatch-v1.0.0
cd threatwatch-v1.0.0
```

## 1. Checksums

```
sha256sum -c SHA256SUMS.txt          # macOS: shasum -a 256 -c SHA256SUMS.txt
```

Every line should end in `OK`. The list comes from the same release as the files, so this catches a damaged or swapped
download, not a release that somebody rewrote. The next check covers that for the APKs.

## 2. Build provenance

```
gh attestation verify threatwatch-v1.0.0-fake-release.apk \
  -R darkpandawarrior/threatwatch-android \
  --signer-workflow darkpandawarrior/threatwatch-android/.github/workflows/release.yml \
  --source-ref refs/tags/v1.0.0 \
  --deny-self-hosted-runners
```

Run it again for `fake-debug.apk`. For the bill of materials of the release APK (`*.cdx.json`, CycloneDX, the runtime
dependencies Gradle resolved), add `--predicate-type https://cyclonedx.org/bom` to the same command.

**It proves** that a file with exactly these bytes was signed for by `release.yml` of this repository, running on a
GitHub runner for that tag, and shows the commit.

**It does not prove** that the code is safe or was reviewed, that the dependencies it downloaded are what their authors
published (their checksums are not recorded), that the build can be reproduced byte for byte, or anything about the
recording, which a person adds by hand.

A tag built while the repository was private has no attestation, and the release notes say so. Running that workflow
run again does not add one; a tag pushed after the repository is public does.

## 3. Signer

```
"$ANDROID_HOME"/build-tools/<version>/apksigner verify --print-certs threatwatch-v1.0.0-fake-release.apk
```

The SHA-256 digest should match `SIGNER.txt`. The certificate name is `CN=Android Debug`: the key is a debug key that
the build machine makes, not a publisher's key. It does not say who built the APK, and it can differ from one release to
the next, so Android may refuse to install one over another. Uninstall the old one first. The two APKs share an
application id, so only one can be installed at a time.
