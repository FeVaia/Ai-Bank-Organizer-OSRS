# AI Bank Organizer (v0.1.0)

An experimental, original RuneLite plugin for Old School RuneScape that creates three different bank layout previews and lets you apply a selected layout using RuneLite's Bank Tags API. It does not move any items on the game server.

## What is included

- Scan the normal bank item container, canonicalizing item IDs and counting known placeholders. Bank filler slots are not treated as items.
- Three styles: Traditional (detailed categories), Efficiency (quick access first), Clean & Compact (no section padding).
- View a full eight-column preview with item sprites supplied by RuneLite, then select **Apply this layout** to open the virtual bank view. The sidebar also shows category counts.
- **Restore original view** returns to the normal bank view. Clicking other bank tabs likewise leaves the custom view. Reapply a layout from the sidebar when desired.
- Local classification uses heuristics and may put unusual items in Other / review. Optional AI classifies items, after which the plugin computes three styles locally; the AI does not send any game actions.
- Save/load a local preset JSON with the selected style and item-ID classifications. Scan the same bank before loading; files with unrelated or no-longer-present IDs are rejected, and new item IDs get local classifications. Presets are not auto-loaded.
- Copies a ready-to-use prompt into your clipboard for ChatGPT and accepts classification JSON back. No API key is necessary for this mode.
- Optional direct OpenAI API request, with a per-request consent dialog and the user's own API key. No key is bundled or persisted. No automatically scheduled requests.

## Windows setup — development build (not a Plugin Hub install yet)

1. Install a Java **JDK 11 or 17** (Eclipse Temurin, not just a JRE) and IntelliJ IDEA Community Edition. See the official [RuneLite Plugin Hub instructions](https://github.com/runelite/plugin-hub#setting-up-the-development-environment).
2. Extract this archive. Open the `ai-bank-organizer` folder in IntelliJ as a Gradle project. Select the installed JDK as the Gradle JVM. The project is pinned to RuneLite 1.13.10 for this development build.
3. From the project's directory in PowerShell run:
   ```powershell
   .\gradlew.bat test
   .\gradlew.bat run
   ```
   Gradle will download the official RuneLite dependencies. The normal RuneLite install does not automatically load this source code.
4. Follow RuneLite's official [Using Jagex Accounts](https://github.com/runelite/runelite/wiki/Using-Jagex-Accounts) instructions for signing into a development client if required. Do not enter your account credentials into this plugin or share them with anyone.
5. Enable **Bank Tags** and then **AI Bank Organizer** in the development client's plugin configuration. Open a bank, click the plugin's gold-and-teal grid sidebar icon, and press **Scan bank**.
6. Choose one of the three layouts, click **Preview layout**, and click **Apply this layout**. Withdraw and redeposit an inexpensive item manually to verify that its quantity and identity stay correct. Click **Restore original view** to compare with your unchanged original bank.
7. Save a preset file if desired. Reopen your bank later, scan and load that file before applying a saved style.

On macOS/Linux, run `./gradlew test` and `./gradlew run` instead.

## Optional AI mode

The local engine works without a subscription, account, or internet request. To use the manual ChatGPT workflow:

1. Scan your bank and click **Copy prompt for ChatGPT**. Confirm the disclosure.
2. Paste the copied prompt into ChatGPT. It includes only item IDs and item names.
3. Copy the returned JSON, click **Paste ChatGPT result** in the plugin, paste and approve.
4. Preview all three AI-assisted styles. The original bank, in-game character, and real item positions have not been changed.

For direct OpenAI integration, obtain your own API key from the [OpenAI developer platform](https://platform.openai.com/api-keys) and ensure API billing is configured separately from ChatGPT. Click **Classify with OpenAI**, review the disclosure, enter your API key and model, and manually approve the request. The model defaults to `gpt-6.1-terra`; model availability varies by API account and may change, so choose another structured-output-capable Responses API model if needed. Never share the API key or add it to GitHub. The project does not contain a secret or use a shared service account.

The direct request uses `https://api.openai.com/v1/responses`, `store: false`, a JSON schema, bounded output and a two-minute timeout. Your IP address and item names/IDs are sent to OpenAI; item quantities, account/character names, bank PINs and Jagex credentials are not included. API usage is billed by OpenAI; `store: false` is not a promise of zero retention. See [OpenAI API documentation](https://developers.openai.com/api/docs/quickstart). You can use local sorting without sending a request. User-chosen preset files contain item IDs/classifications, not credentials. RuneLite's own Bank Tags settings may synchronize through your RuneLite configuration account.

## Safety and known limits

- No simulated mouse or keyboard inputs, menu actions, withdrawals, deposits, item drags, game packet injection, or physical bank reordering. All applied views use RuneLite's public `BankTagsService`, `TagManager`, and `LayoutManager` APIs.
- On apply, bank IDs are checked against the scanned snapshot. If bank composition changed, scan again. On login/world-hop, the panel clears its previous snapshot. Disable the plugin or restore the view to remove its ephemeral tag layout. A preset file is deliberately saved only on request.
- A bank can contain noted and placeholder variants; the scanner groups by RuneLite's canonical item ID, so counts describe canonical item types rather than every raw variant slot. Separate storage such as potion storage, seed vault, house storage and group storage is outside the MVP's normal bank snapshot.
- The local categories are heuristic rather than definitive. A category assignment is a suggestion, not a recommendation to sell or destroy anything. Missing AI IDs fall back to local classification and unknown/duplicate IDs are rejected before generating layouts.
- Virtual layouts may use placeholders and blank gaps. RuneLite's bank rendering controls the actual displayed sprite/stack and may handle special variants differently from the preview. Withdrawals and deposits still need manual user actions.
- A successful compile does not verify the live plugin. No OSRS account was accessed, no in-game interactions were performed, and the live bank integration and API call have not been exercised as part of this delivery. Test in development mode before considering publication.

## Plugin Hub submission (after your in-game test)

This is a source-code project only, **not published or approved**. RuneLite makes the final decision about accepting any third-party plugin.

1. The repository owner is FeVaia; `author=FeVaia` is already set in `runelite-plugin.properties`. Review the source, README, license and privacy disclosure. If the RuneLite version has changed, update and retest the pinned dependency in `build.gradle`.
2. Use the public repository [FeVaia/Ai-Bank-Organizer-OSRS](https://github.com/FeVaia/Ai-Bank-Organizer-OSRS) and commit the source files, Gradle wrapper and metadata. Do not include API keys, banking preset files, build outputs, or your private data.
3. Fork [runelite/plugin-hub](https://github.com/runelite/plugin-hub), make a branch, and create `plugins/ai-bank-organizer` with two lines:
   ```text
   repository=https://github.com/FeVaia/Ai-Bank-Organizer-OSRS.git
   commit=YOUR_FULL_40_CHARACTER_GIT_COMMIT_HASH
   ```
4. Open a pull request describing the virtual view, the optional direct AI request, exactly what is sent, and how users opt in. Include the source repository and in-game screenshots of the feature (avoid private account details). Disclose that the project was AI-assisted. Address CI and reviewer feedback; in particular, the API key entry and external bank-data feature require reviewer consideration.
5. Upon review and merge, users should be able to find the plugin by its display name in the Plugin Hub. Review is not guaranteed; the optional online AI mode may require changes or removal for a public release.

Official references: [Plugin Hub submission steps](https://github.com/runelite/plugin-hub#submitting-a-plugin) and [review process](https://github.com/runelite/runelite/wiki/Plugin-Hub-Review). This plugin is not affiliated with Jagex, RuneLite or OpenAI.

## Verification performed

The source was compiled for Java 11 using Eclipse's Java compiler and actual RuneLite 1.13.10 client/API artifacts, Gson, OkHttp and other published transitive libraries. Eight JUnit tests passed, covering complete and distinct layouts, a simulated 1,000-item bank, common local classifications, AI category overrides, missing items, invented/duplicate IDs, invalid categories and data minimization. The Gradle wrapper download could not start in the creation workspace due to its Java network restrictions; the actual Gradle build and live RuneLite launch remain to be verified on your PC.
