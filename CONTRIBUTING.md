# Contributing

1. Fork, branch (`feature/...`), commit, open a PR.
2. Requirements: JDK 17+, Maven 3.6+. Run `mvn clean package` before submitting; CI should stay green.
3. **Hard rule:** no code path may parse player-controlled text as MiniMessage (or any markup). If you need to display player text, use `Placeholder.unparsed` or `Component.text`.
4. Keep dependencies minimal; anything new must be justified in the PR.
5. Platform parity: changes to command behavior must land in both `clevermsg-velocity` and `clevermsg-paper` (shared logic lives in `clevermsg-core`).
