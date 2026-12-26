# Selected export checks for 0.77

This branch tests the selected-clip timeline and confirmation logic with synthetic clips and a stub editor. Only the test classes run on the JVM and Android runtime. No APK, recordings, or signing files are part of the test.

The seven-clip fixture selects indices 5, 1, 3 and 4 in that order. Expected output indices are 1, 3, 4 and 5 with no gaps. A second pass checks a selected audio layer across two disjoint time ranges.

This does not test Compose interactions or the device media encoder.
