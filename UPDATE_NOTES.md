# How to apply this update

1. Copy everything in this folder over your repository root (it only adds or replaces whole files).
2. From the repository root run:  `python3 tools/apply_features.py`
   It makes the small in-place edits to existing files, rewrites the portal blockstate, and regenerates the
   chaos data. If an edit's anchor is not found it tells you which one; nothing is half-written.
3. `./gradlew build` and send me the first compile errors, if any (nothing here could be compiled in my sandbox).
4. Commit the regenerated `src/main/resources/data/endless_portals/**` files, or CI's `--check` will complain.
