# Axiomgram 1273 — source checkpoint

Migration of the supplied Axiomgram UI/customizations onto pinned Exteraless 13.4.6.
Target: `13.4.6-Axiomgram.1.1.4`, package `com.axiomgram.app`.

**Not an APK or verified Android release.** Host regressions, Java syntax and XML checks pass; Android typecheck, native build and prolonged device testing remain pending.

Read [migration details](docs/AXIOM_MIGRATION.md), [validation status](docs/AXIOM_VALIDATION.md) and [build instructions](BUILDING.md). The 23 external dependency trees are restored with `python3 Tools/fetch_pinned_dependencies.py`; their exact commits are locked in `docs/pinned-submodules.json`.

Original project licenses and attributions are retained. Exteraless upstream: https://github.com/exteraless/exteraless.
