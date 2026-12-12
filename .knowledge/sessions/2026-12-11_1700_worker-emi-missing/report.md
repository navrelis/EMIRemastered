# emi-missing report
Branch mc/missing-ingredients (EMI), emi-missing-ingredients (Simple Storage Remastered worktree F:/Coding/SimpleStorageRemastered_emi, Fabric-1.21.1 jar built).
Cause: EMI's default fill tooltip only said "Not enough ingredients"; no list existed (red slot tint exists upstream and in our code, but only while hovering the fill button). Simple Storage's EMI handler counted network items and drew the red tint only when its "smart item search" option was on; off = network not counted, no tint.
Changes: EmiPlayerInventory.getMissingLines + EmiRecipeHandler.getTooltip list "- Item xN" in red; SSR EmiTransferHandler always counts stored items and uses EMI's renderMissing.
Evidence: docs/missing-shots/crafting-table.png (diamond x2, stick x1, slots tinted), ssr-terminal.png (1 diamond in inventory + 1 in network chest: diamond x1, stick x1). Before the SSR fix terminal showed x2 and no tint.
Open: tag ingredients list the first stack's name; red tint only on fill-button hover (as upstream); SSR fix only in Common-1.21.1 (1.20.1 untouched); built jar is v6.0.1 from main (installed is 6.1.0); no tests added.

## Task 2: release 2.1.3 prepared (not pushed, not uploaded, not started in game)
getMissingLines: empty getEmiStacks() would have crashed (get(0)); no line cap; fluids showed as "x81000". Fixed all three (cap 10 + emi.missing_more in en_us/de_de; fluids via EmiRenderHelper.getAmountText).
Version 2.1.3 (gradle.properties), CHANGELOG.md, docs/CURSEFORGE_CHANGELOG.md.
`./gradlew build` exit 0, 512 tests, 0 failed, 0 skipped (new: MissingLinesCapTest, 2; empty-stacks and fluid paths not unit-tested).
Jar build/libs/EMIRemastered-1.21.1-2.1.3-Fabric.jar sha256 e0232d963cd0d21c556dfdd4510dc2cf2204da7a68eecd94ccde159659acbb86
Unverified: fluid lines and the cap not seen in game. No background tasks.
