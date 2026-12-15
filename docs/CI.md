# CI notes

What CI does that a local run does differently.

## Tests that read process-wide state

- `TcpBridgeCoreTest.orderlyCloseDoesNotLingerTwoSeconds` and
  `TcpBridgeCoreTest.aClientThatNeverAnswersTheOriginsFinHoldsTheFlowAboutTwoSecondsNotLonger` do not run under a plain
  `JUnitCore` run of that class: both call `c.syn()!!` and get null (no SYN-ACK within 3 s), so they fail with an NPE.
  Measured 2026-12-15 on the unmodified file, so it is the runner, not the test: they pass through Gradle
  (`:app:testDebugUnitTest`), which is how CI runs them and how main is green. Run the class with Gradle, not with a
  hand-built JUnit command line.
