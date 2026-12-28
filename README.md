ESHRA SAT v6.2.5 — Faster Initial Channel Display + File Open

Based on the user's working v5.9.4 source.

Changes:
- Increased the first visible channel batch from 40 to 80.
- Increased subsequent lazy-render batches from 40 to 80 while preserving one continuous outer scroll.
- Prevented the satellite Spinner callback from launching a redundant filter pass during file initialization; exactly one filter pass is started after metadata is ready.
- Kept binary file reading and Sunplus parsing on the existing background worker.
- Did not alter Sunplus binary parsing, encoding, or save logic.

Build with the existing GitHub Actions workflow. Gradle build was not run in this environment. Test on the 1189-channel sample/device to confirm the larger batches remain smooth.


Release v6.2.5: fixed Kotlin argument binding for the SUNPLUS and M3U launcher cards (`action` and `params` are now passed explicitly). Version code 37.
