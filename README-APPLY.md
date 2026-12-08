# Apply the Digital Bank fix

Use either method from the root of an unpacked `digitalbank-update-main` repository.

## Method 1: overlay the files

Copy the contents of this directory over the repository root, preserving paths.
Only three production files are replaced; two tests and `MODIFICATIONS.md` are added.

## Method 2: apply the patch

```bash
git apply --check digitalbank-update-fixes.patch
git apply digitalbank-update-fixes.patch
cd bank
./mvnw test
```

The patch is relative to the repository root and was verified with `git apply --check` against the supplied source snapshot.
