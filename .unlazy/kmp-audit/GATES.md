# Gates: Ptilo Android / KMP migration audit

OWNS: docs/ANDROID_KMP_AUDIT.md, .unlazy/kmp-audit/**

Scope: Audit active Gradle modules and Ptilo platform boundaries without modifying existing implementation or build configuration.

- [ ] G1: Every included Gradle module has a dependency, platform compatibility and migration-cost assessment in the report.
  EVIDENCE: pending

- [ ] G2: JLAYER, both SQLite stacks, Pixiv networking and shared/desktop/Android entry points have file-backed findings, with static evidence separated from build and runtime validation.
  EVIDENCE: pending

- [ ] G3: The report identifies reusable files, phased acceptance criteria and validation limitations without claiming unrun Android compatibility.
  EVIDENCE: pending

- [ ] G4: The delivered audit document and ledger obey the single-file 1000 physical-line limit.
  CHECK: python3 -c 'from pathlib import Path; paths = [Path("docs/ANDROID_KMP_AUDIT.md"), Path(".unlazy/kmp-audit/GATES.md")]; counts = {str(p): len(p.read_bytes().splitlines()) for p in paths}; print(counts); assert all(n <= 1000 for n in counts.values()); print("AUDIT_LINE_LIMIT_OK")'
  EXPECT: AUDIT_LINE_LIMIT_OK
  EVIDENCE: pending
