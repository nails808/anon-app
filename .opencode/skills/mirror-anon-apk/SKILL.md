---
name: mirror-anon-apk
description: Download the latest anon.apk from nails808/anon-app, upload it to the matching release in nails808/anon with clobber, then delete the local copy. Use when asked to mirror or republish anon.apk to the anon repo.
---

# Mirror anon.apk to nails808/anon

Run from the repository root. Requires the GitHub CLI (`gh`) authenticated with permission to upload release assets to `nails808/anon`.

## Steps

1. Download the latest `anon.apk` asset from `nails808/anon-app`:

   ```bash
   gh release download --repo nails808/anon-app --pattern anon.apk --output anon.apk --clobber
   ```

2. Resolve the version from the latest `nails808/anon-app` release and confirm the file downloaded:

   ```bash
   VERSION=$(gh release view --repo nails808/anon-app --json tagName -q .tagName)
   test -s anon.apk
   ```

3. Upload (clobbering any existing asset) to the matching release in `nails808/anon`:

   ```bash
   gh release upload "$VERSION" anon.apk --repo nails808/anon --clobber
   ```

4. Only after the upload succeeds, delete the local copy:

   ```bash
   rm -f anon.apk
   ```

## Notes

- The target release tag (`$VERSION`) must already exist in `nails808/anon`; `gh release upload` does not create releases.
- If any step fails, stop and report the error. Do not delete `anon.apk` unless the upload succeeded.
- Do not print tokens or secret values.
