package com.threed.app.ui.i18n

/** English — the primary language of the app. */
object StringsEn : Strings {

    override val tabBrowser = "Browser"
    override val tabLibrary = "Library"
    override val tabSettings = "Settings"
    override val tabHelp = "Help"

    override val addressLabel = "Address"
    override val addressHint = "Paste a 3D viewer link"
    override val back = "Back"
    override val forward = "Go"
    override val go = "Open"
    override val reload = "Reload"
    override val moreActions = "More"
    override val openInBrowser = "Open in browser"
    override val clearCookiesSignOut = "Clear cookies (sign out)"
    override val goHome = "Start page"
    override val extract = "Extract"
    override val extracting = "Extracting…"
    override fun modelsDetectedFmt(n: Int) = if (n == 1) "1 model found" else "$n models found"
    override val detectedModelsTitle = "Found on this page"
    override fun detectedOnPageFmt(n: Int) = if (n == 1) "1 file" else "$n files"
    override val saveAll = "Save all"
    override val saveDetectedModel = "Saving model"
    override val busyStillRunning = "This is taking longer than usual — please wait"
    override val save = "Save"
    override val alreadySaved = "Already in library"
    override fun savingFmt(index: Int, total: Int) = "Saving $index of $total…"
    override fun savedCountFmt(n: Int) = if (n == 1) "1 saved" else "$n saved"
    override fun alreadyPresentCountFmt(n: Int) = if (n == 1) "1 already there" else "$n already there"
    override fun failedCountFmt(n: Int) = if (n == 1) "1 failed" else "$n failed"
    override val nothingToSave = "Nothing to save"
    override val modelSaved = "Saved to your library"
    override val alreadyInLibrary = "Already in your library"
    override fun gltfSiblingsSavingFmt(count: Int) =
        "glTF found — loading $count companion files…"

    override fun gltfPackedFmt(count: Int) =
        "Saved as GLB ✓ — $count companion file(s) embedded, now self-contained"

    override fun saveFailedSummaryFmt(failed: Int, reason: String) =
        if (failed == 1) "1 failed: $reason" else "$failed failed: $reason"

    override fun saveFailedWithReasonFmt(reason: String, detail: String) =
        if (detail.isBlank()) "Error: $reason"
        else "Error: $reason ($detail)"

    override val saveFailedTooLarge =
        "the file is larger than your size limit"

    override val saveFailedHttp =
        "the server refused to hand the file out (status 403/404)"

    override val saveFailedNotAModel =
        "the answer wasn't a 3D model"

    override val saveFailedNetwork =
        "the connection dropped or took too long"

    override val saveFailedMissingSiblings =
        "the glTF needs buffer and texture files next to it"

    override val saveFailedRepack =
        "the glTF couldn't be packed into a GLB"

    override val saveFailedUnknown =
        "the cause is unclear"

    override fun gltfMissingFmt(files: String) =
        "Not saved: this .gltf needs $files. Without them the file would be unusable."

    override fun compressedNeedsDecoderFmt(summary: String) =
        "Saved ($summary). Unpacking is turned off, so the file still needs a decoder to open."
    override fun compressedOptionalFmt(summary: String) =
        "Saved ($summary). Unpacking is turned off — the file still opens, " +
            "just with less detail."
    override fun unpackingFmt(summary: String) = "Saved ✓ — $summary, unpacking…"
    override val unpackedOk = "Unpacked and saved as a second copy ✓"
    override val unpackFailed = "Original saved, but unpacking did not work. The original is still usable."
    override val unpackTimeout = "Original saved. Unpacking is taking unusually long — check the library later."
    override fun tooLargeToUnpackFmt(mb: Long) =
        "Saved. At $mb MB the model is too large to unpack on the device — " +
            "the original stays usable and needs a decoder in your 3D program."
    override fun savedOriginalFailedFmt(error: String) = "Original saved, unpacking failed: $error"
    override val sceneSaved = "Model extracted and saved to your library ✓"
    override val openedInBrowser = "Opened in your browser — sign in, then come back and reload"
    override val signedOut = "Signed out, cookies cleared"
    override val noBrowserFound = "No browser found"
    override fun loadFailedFmt(error: String) =
        if (error.isBlank()) "Could not load the page. Check your connection." else "Could not load the page: $error"
    override val loginNeedsRealBrowser =
        "This page needs a real browser. Use \"Open in browser\" from the menu."
    override fun formatAndSourceFmt(format: String, source: String) = "$format · $source"

    override fun libraryTitleFmt(n: Int) = "Library ($n)"
    override val search = "Search"
    override val favoritesOnly = "Favorites only"
    override val allModels = "Show all"
    override val sort = "Sort"
    override val sortNewest = "Newest first"
    override val sortOldest = "Oldest first"
    override val sortLargest = "Largest first"
    override val sortName = "Name (A to Z)"
    override fun storageLineFmt(count: Int, size: String) =
        if (count == 1) "1 model · $size used" else "$count models · $size used"
    override val emptyLibrary = "No models yet.\nOpen the browser and extract your first one."
    override val emptyFavorites = "No favorites yet.\nTap the heart on a model to mark it."
    override val noSearchResults = "Nothing matches that search."
    override val selectAll = "Select all"
    override val selected = "Selected"
    override fun selectedCountFmt(n: Int) = if (n == 1) "1 selected" else "$n selected"
    override fun deleteSelectionQuestionFmt(n: Int) =
        if (n == 1) "Delete 1 model?" else "Delete $n models?"
    override fun deleteSelectionBodyFmt(n: Int) =
        if (n == 1) {
            "The model and its metadata are removed for good. This cannot be undone."
        } else {
            "These $n models and their metadata are removed for good. This cannot be undone."
        }
    override fun deletedCountFmt(n: Int) = if (n == 1) "1 model deleted" else "$n models deleted"
    override val addFavorite = "Add to favorites"
    override val removeFavorite = "Remove from favorites"
    override val favorite = "favorite"
    override val notSelected = "not selected"
    override val selectedSpoken = "selected"
    override val toggleSelection = "Select or deselect"
    override val startSelection = "Start selection"
    override val openModel = "Open"
    override val badgeUnpacked = "unpacked"
    override fun badgeCompressedFmt(name: String) = "compressed ($name)"
    override val libraryUnreadable = "Library can't be read"
    override val libraryUnreadableBody =
        "The database won't open — the file is most likely damaged. A fresh attempt often helps."
    override val retry = "Try again"
    override val resetLibrary = "Reset library"
    override val resetLibraryQuestion = "Reset the library?"
    override val resetLibraryBody =
        "All library entries will be removed. The model files stay on your device but will no longer appear in the app."
    override val reset = "Reset"
    override val cancel = "Cancel"

    override val model = "Model"
    override val loadingModel = "Loading model…"

    override val modelMissing = "This model no longer exists"

    override val modelMissingBody =
        "The entry was deleted — either here or another way. " +
            "Going back to the library shows what is still there."
    override val previewUnavailable = "Preview not available"
    override fun previewUnsupportedFmt(format: String) =
        "The preview can't load ${format.uppercase()} files. " +
            "The file itself is fine — export it and open it in a 3D program."

    override val previewExternalReferences =
        "This glTF points at buffers and textures stored next to it. " +
            "They aren't part of what was saved — export it only if you have the companion " +
            "files, or reload the page."

    override val previewEmptyFile =
        "The file is empty. The download probably stopped early — please save it again."

    override val previewUnavailableBody =
        "The model is saved and can be exported, but it can't be displayed — usually an unsupported format or missing decoder."
    override val tryAgain = "Try again"
    override val loadingModelText = "Loading model…"
    override val fileMissing = "File no longer there"
    override val fileMissingBody = "The entry can be removed."
    override val export = "Export"
    override val openWith = "Open with"
    override val open = "Open"
    override val share = "Share"
    override val rename = "Rename"
    override val delete = "Delete"
    override val deleteQuestion = "Delete this model?"
    override val deleteBody = "The model and its metadata will be removed for good. This can't be undone."
    override val renameTitle = "Rename model"
    override val name = "Name"
    override val save_ = "Save"
    override fun renamedFmt(name: String) = "Renamed to $name"
    override val exportedOk = "Saved to Download/ThreeD ✓"
    override val exportFailed = "Export failed — check free storage space"
    override val exportFailedHint =
        "Either storage is full or Android refused the write. Free up space and try again."
    override val exportNoSpace =
        "Export failed: storage is full. Free up space and try again."
    override val exportRejected =
        "Export failed: Android refused the write to Download/ThreeD. " +
            "Does another app have the file open?"
    override val exportPermissionNeeded =
        "On Android 8 and 9 the Downloads folder needs a permission. " +
            "Without it, saving here is not possible."
    override val exportSourceMissing =
        "The model file is gone — it was probably deleted outside the app."
    override val fileGone = "The file is no longer there"
    override val noAppToOpen = "No app found that can open this format"
    override val metadata = "Metadata"
    override val extrasBlock = "Extra data (extras)"
    override val format = "Format"
    override val size = "Size"
    override val source = "Source"
    override val page = "Page"
    override val extraction = "Extraction"
    override val vertices = "Vertices"
    override val triangles = "Triangles"
    override val meshes = "Meshes"
    override val points = "Points"
    override val lines = "Lines"
    override val nodes = "Nodes"
    override val materials = "Materials"
    override val textures = "Textures"
    override val embeddedImages = "Embedded images"
    override val animations = "Animations"
    override fun animationCountFmt(count: Int) =
        if (count == 1) "1 animation" else "$count animations"
    override val animationRigging = "rigging"
    override val animationRiggedPoseOnly = "Rigged but not animated (rest pose)"
    override val animationBlendshapesOnly = "Blendshapes without animation"
    override val animationStatic = "Static"
    override val animationPoseOnly = "The model is rigged but contains no animation."
    override fun animationPoseOnlyJointsFmt(joints: Int) =
        "The model is rigged ($joints joints) but contains no animation — " +
            "the pose shown is the rest pose."
    override fun animationBlendshapesCountFmt(count: Int) =
        if (count == 1) "1 blendshape can be adjusted by hand but is not animated."
        else "$count blendshapes can be adjusted by hand but are not animated."
    override val animationPathTranslation = "position"
    override val animationPathRotation = "rotation"
    override val animationPathScale = "scale"
    override val animationPathWeights = "weights"
    override val animationDuration = "Animation duration"
    override val animationPaths = "Animated properties"
    override val animationChannels = "Animation channels"
    override val animationPlay = "Play"
    override val animationStop = "Pause"
    override val animationPoseOnlyShort = "Rest pose only — no animation"
    override val skins = "Skins"
    override val morphTargets = "Morph targets"
    override val compression = "Compression"
    override val compressionNone = "none"
    override val compressionUnpacked = "unpacked (uncompressed)"
    override fun compressionOriginalFmt(name: String) = "$name — original, needs a decoder to open"
    override val lights = "Lights"
    override val cameras = "Cameras"
    override val gltfVersion = "glTF version"
    override val generator = "Generator"
    override val copyright = "Copyright"
    override val extensions = "Extensions"
    override val extensionsRequired = "Required extensions"
    override val yes = "Yes"
    override val no = "No"

    override val settingsTitle = "Settings"
    override val strategies = "Extraction strategies"
    override val sceneExportLabel = "Scene re-export (Three.js / Babylon)"
    override val sceneExportDesc =
        "Highest quality: exports the whole scene with materials, animations and textures."
    override val webGlLabel = "Record WebGL buffers"
    override val webGlDesc =
        "Rebuilds geometry from the graphics context when a page offers no exporter."
    override val networkLabel = "Watch network traffic"
    override val networkDesc =
        "Spots model files as the page loads them (.glb, .gltf, .fbx, .obj, .usdz, …)."
    override val jsHookLabel = "Intercept JavaScript loading"
    override val jsHookDesc = "Catches model data that the page fetches with JavaScript."
    override val decodeLabel = "Unpack compressed models"
    override val decodeDesc =
        "Draco, meshopt and KTX2 get resolved when saving (the decoders ship with the app). " +
            "The result opens in any 3D program."
    override val domScanLabel = "Scan the page source"
    override val domScanDesc =
        "Looks for model references in the page (model-viewer, data attributes, script JSON)."
    override val downloads = "Downloads & limits"
    override val timeoutLabel = "Time limit per download"
    override val timeoutUnlimited = "unlimited"
    override fun timeoutFmt(seconds: Int) = "${seconds}s"
    override val maxSizeLabel = "Maximum model size"
    override val maxSizeUnlimited = "unlimited"
    override fun maxSizeFmt(mb: Int) = "${mb} MB"
    override val maxSizeHint =
        "0 MB means unlimited. Very large models can fill your device storage — a limit protects you."
    override val storage = "Storage"
    override fun storedFmt(info: String) = "Stored: $info"
    override val refresh = "Refresh"
    override val cleanup = "Clean up"
    override fun cleanupResultFmt(n: Int) = "$n missing file(s) removed"
    override val cleanupNothing = "All good — nothing missing"
    override val browserStart = "Start page and search"
    override val browserStartDesc =
        "The page the browser opens on start and via \"Home\". Any viewer works — " +
            "log in there, extract, done."
    override val startUrlLabel = "Start page (empty = built-in example)"
    override val searchEngineLabel = "Search engine"
    override val searchEngineHint = "{q} is replaced by the search term"
    override val resetToDefault = "Reset"
    override val language = "Language"
    override val languageDesc = "Applies immediately. English is the main language."
    override val browserAndLogin = "Browser & sign-in"
    override val browserAndLoginBody =
        "ThreeD reports itself as regular Chrome (without the WebView marker \"; wv\"), " +
            "so pages don't show browser or version errors. Sign-in buttons that embedded " +
            "browsers block outright (Google, Apple, Microsoft) are opened in your real " +
            "browser; come back and reload afterwards — you stay signed in."
    override val about = "About ThreeD"
    override val aboutBody =
        "ThreeD 1.0.0\n" +
            "Extract 3D models from online viewers.\n" +
            "Free and open-source components only:\n" +
            "Kotlin, Jetpack Compose, Material 3, Room, Coil, HttpURLConnection,\n" +
            "SceneView/Filament, Three.js, Babylon.js, Draco,\n" +
            "meshoptimizer, KTX-Software, gltf-transform.\n\n" +
            "Only extract models you have the rights to use. No bypassing DRM or paywalls."
    override val showIntroAgain = "Show introduction again"
    override val introReset = "The introduction will appear on the next start"

    override val legalTitle = "Before you start"
    override val legalAccept = "I understand"
    override val legalBody =
        "ThreeD saves 3D models that websites you open already send to your device. " +
            "How you use them is your responsibility.\n\n" +
            "• Check that you have the rights to the model (copyright, licence, the site's terms).\n" +
            "• Keep licence notices intact — e.g. CC-BY requires naming the author.\n" +
            "• Do not use ThreeD to get around paywalls, access controls or copy protection.\n" +
            "  The app does not decrypt anything and does not bypass DRM.\n" +
            "• Only sign in on sites you trust; your credentials go to the site you opened, nowhere else.\n\n" +
            "All models stay on your device. No tracking, no analytics, no ads.\n\n" +
            "Bundled open-source components: Kotlin, Jetpack Compose, Material 3, Room, " +
            "Coil (Apache 2.0), SceneView and Filament (Apache 2.0), Three.js (MIT), " +
            "Babylon.js (Apache 2.0), Draco and Basis Universal (Apache 2.0), " +
            "meshoptimizer (MIT)."

    override val helpTitle = "Help"
    override val helpIntro =
        "Everything ThreeD can do, in the order you'll need it. Skim the sections or " +
            "run the short guided tour."
    override val helpStartWizard = "Start guided tour"
    override val helpSearch = "Search help"
    override val helpNoResults = "No section matches that word."
    override val helpSectionQuickStart = "Quick start"
    override val helpSectionExtraction = "How extraction works"
    override val helpSectionCompressed = "Compressed models"
    override val helpSectionLogin = "Signing in"
    override val helpSectionLibrary = "Library and preview"
    override val helpSectionSettings = "Settings explained"
    override val helpSectionProblems = "When something goes wrong"
    override val helpSectionLegal = "Rights and responsibility"
    override val helpSectionGlossary = "Glossary"
    override val helpSectionShortcuts = "Buttons and symbols"
    override val helpBodyShortcuts =
        "**Round button, bottom right** — Extract. Tries every strategy on the current page.\n\n" +
            "**Chip at the top** — shows how many files were spotted. Opens the list.\n\n" +
            "**Download arrow** next to a file — save that one.\n\n" +
            "**Check mark** next to a file — it's already in your library.\n\n" +
            "**Heart in the library bar** — favorites only.\n\n" +
            "**Sort button in the library bar** — newest, oldest, largest, name.\n\n" +
            "**Menu (⋮) in the browser** — open in a real browser, clear cookies, start page.\n\n" +
            "In the detail view: **arrow down** exports to Download/ThreeD, **chain** opens it in " +
            "another app, **share** sends it on, **pencil** renames, **trash** deletes after asking.\n\n" +
            "**The language button in the top bar** switches between English and German at any " +
            "time — nothing is lost, the open page stays."

    override val helpBodyQuickStart =
        "1. Go to the **Browser** tab and type or paste the address of a page that shows a 3D model.\n" +
            "2. Wait until the model has appeared on screen. Most viewers only download the file once it's visible.\n" +
            "3. Tap the round **Extract** button. ThreeD first tries to export the live scene, then falls back to recording the graphics buffers.\n" +
            "4. If that finds nothing, tap the **\"… models found\"** chip at the top. It lists every file the page loaded — tap the download icon next to one, or **Save all**.\n" +
            "5. Open the **Library** tab. Your model is there, with a preview and all metadata.\n\n" +
            "The first model is usually the slow one. After that you know where to look."

    override val helpBodyExtraction =
        "ThreeD tries five strategies, in order of quality:\n\n" +
            "**1. Scene re-export (Three.js)** — If the page uses three.js, the live scene graph is handed to the official exporter. This keeps materials, textures, animations, skinning and morph targets. This is the best result you can get.\n\n" +
            "**2. Scene re-export (Babylon.js)** — The same idea for Babylon pages, via Babylon's glTF exporter.\n\n" +
            "**3. Intercepting JavaScript loads** — The page's own `fetch` and `XMLHttpRequest` calls are observed. When a model file goes by, the bytes are copied. This also catches files that are built in memory and never exist as a URL.\n\n" +
            "**4. Network watching** — Every request the page makes is checked for model file types. Files that are only ever referenced by URL are downloaded afterwards, with your cookies, so signed-in content works.\n\n" +
            "**5. WebGL buffer reconstruction** — Last resort. The raw vertex data sent to the graphics chip is recorded and rebuilt into geometry. You get the shape, but no materials and no textures. Enough to re-texture the model yourself, not more.\n\n" +
            "You can switch each strategy on or off in Settings. Leave them all on unless a page misbehaves."

    override val helpBodyCompressed =
        "\"Encrypted\" models are almost never encrypted. In practice there are four different causes:\n\n" +
            "**Compression (the usual case).** Draco, meshopt and KTX2 shrink geometry and textures. The file is perfectly valid — it just needs a decoder. In Blender, Windows 3D Viewer or Godot it stays grey or won't open at all. ThreeD ships the official decoders and unpacks the file for you: you get a second entry marked **unpacked** that opens anywhere. The original stays untouched.\n\n" +
            "**Nothing is downloaded.** Some viewers build geometry directly in the graphics memory. There is no file to fetch; the WebGL recorder is the only way in (see \"How extraction works\").\n\n" +
            "**A signed link.** What looks like protection is often a time-limited URL. ThreeD sends your cookies and the referring page along, which is usually enough.\n\n" +
            "**Real encryption or DRM.** Content that is genuinely encrypted cannot be read without the key. ThreeD does not break it and does not try.\n\n" +
            "Unpacking is on by default. You can switch it off in Settings if you want the original file only."

    override val helpBodyLogin =
        "Some sites need an account before they show models. Two things can get in the way:\n\n" +
            "**\"Browser not supported\".** Android's built-in browser identifies itself with a marker (`; wv`) that many sites treat as outdated. ThreeD strips that marker and reports its real Chrome version — nothing is faked, and the messages stop.\n\n" +
            "**Google, Apple and Microsoft refuse embedded browsers.** Since 2021 Google blocks its sign-in inside any app's built-in browser, on purpose: the app could read what you type. There is no way around it, and pretending otherwise would be unsafe. When ThreeD spots one of those pages it opens your real browser instead. Sign in there, press back, and reload the page — you stay signed in.\n\n" +
            "You can trigger that yourself any time: menu (⋮) → **Open in browser**.\n\n" +
            "**Clear cookies (sign out)** in the same menu removes the saved session if you shared the device."

    override val helpBodyLibrary =
        "The library lists everything you saved, newest first.\n\n" +
            "**Finding things.** Search matches names, source addresses and formats. The heart in the top bar shows favorites only; the sort button orders by date, size or name. The line under the search field tells you how much space your models take.\n\n" +
            "**Badges.** *unpacked* means the file needs no decoder. *compressed* means it is the untouched original — usable, but only with a decoder.\n\n" +
            "**The detail view** shows a live 3D preview you can rotate with one finger and zoom with two. Below it: every piece of metadata ThreeD could read from the file — vertex and triangle counts, materials, textures, animations, the generator that made it, and the licence if the file carries one.\n\n" +
            "**Export** writes the file to `Download/ThreeD` keeping its original extension and type. **Share** hands it to another app. **Rename** matters more than it sounds: many servers name files after an internal ID, so entries end up called `7f3a`.\n\n" +
            "If a file has disappeared (Android clears app storage under pressure), the entry says so and the library offers to clean up."

    override val helpBodySettings =
        "**Extraction strategies** — switch the five methods on or off. All on is the right default.\n\n" +
            "**Unpack compressed models** — resolves Draco, meshopt and KTX2 while saving. On by default; turn it off to keep only the original file.\n\n" +
            "**Time limit per download** — how long a single file may take. Slow connections need more; the default of 120 seconds suits most.\n\n" +
            "**Maximum model size** — a guard against a single huge file filling your storage. 0 means unlimited.\n\n" +
            "**Storage** — shows what your models take. *Clean up* removes entries whose file is gone. *Reset library* is for a damaged database and drops only the list, never the files themselves.\n\n" +
            "**Language** — English or German, applies immediately.\n\n" +
            "**Show introduction again** — brings back the guided tour and the responsibility notice."

    override val helpBodyProblems =
        "**Nothing is found on the page.** Use the page a little: rotate the model, switch to another view, open the gallery. Viewers often load the file only when it's needed. Then try Extract again, or look at the \"… models found\" list.\n\n" +
            "**The model is found but the download fails.** Either the link expired (reload the page and extract again), or you're signed out. Check the format column — an `html` entry means the server sent an error page instead of a model.\n\n" +
            "**The preview stays black.** The file saved but Filament can't display it. Compressed originals do this; check whether an entry marked *unpacked* exists too. If not, enable unpacking and save again.\n\n" +
            "**The model looks wrong in another program.** That's the WebGL fallback: geometry only, no materials. Try Extract once more on the same page — the scene exporter may work now that the model is fully loaded.\n\n" +
            "**Sign-in loops back to the login page.** A few sites tie the session to the browser that started it. Open the site in your real browser, sign in, and use ThreeD for pages that don't need the login."

    override val helpBodyLegal =
        "ThreeD saves what a page you opened already sends to your device. That does not make every model yours to keep.\n\n" +
            "**Check the licence.** Many models are CC0 (free) or CC-BY (free with credit). Commercial models are usually licensed to one account and one use. The site's terms decide, not the fact that the file arrived on your phone.\n\n" +
            "**No bypassing.** ThreeD does not decrypt, does not break DRM, and does not get around paywalls or access controls. If content is locked, it stays locked.\n\n" +
            "**Your credentials** go to the site you opened — ThreeD reads nothing from the forms and stores no passwords.\n\n" +
            "**Everything stays local.** No account, no upload, no analytics. Deleting a model removes the file from your device."

    override val helpBodyGlossary =
        "**GLB** — a single-file 3D format. Geometry, materials and textures in one file. What ThreeD saves.\n\n" +
            "**glTF** — the same format as text plus separate files. GLB is its packaged form.\n\n" +
            "**Draco / meshopt** — compression for geometry. Shrinks the mesh, needs a decoder to read.\n\n" +
            "**KTX2 / Basis Universal** — compression for textures. Needs a transcoder.\n\n" +
            "**WebGL** — the interface pages use to draw 3D. ThreeD can record what goes through it.\n\n" +
            "**Scene graph** — the live structure a 3D engine keeps in memory. Exporting it gives the best result.\n\n" +
            "**Custom Tab** — a real browser window opened from inside an app, with the address bar visible.\n\n" +
            "**User agent** — the line a browser sends to identify itself. Sites use it to decide what to show."

    override val wizardSkip = "Skip"
    override val wizardBack = "Back"
    override val wizardNext = "Next"
    override val wizardDone = "Start using ThreeD"
    override fun wizardStepFmt(step: Int, total: Int) = "Step $step of $total"
    override val wizardWelcomeTitle = "Welcome to ThreeD"
    override val wizardWelcomeBody =
        "ThreeD saves 3D models from websites as GLB files — the whole model, with textures " +
            "and materials wherever the page offers them.\n\n" +
            "This short tour takes about a minute. You can skip it and read everything later " +
            "under Help."
    override val wizardLegalTitle = "Your responsibility"
    override val wizardLegalBody =
        "ThreeD saves what a page already sends to your device. Whether you may keep and use " +
            "a model is decided by its licence and the site's terms — please check before you " +
            "publish anything.\n\n" +
            "ThreeD does not decrypt content and does not get around paywalls, access controls " +
            "or DRM. Everything stays on your device."
    override val wizardLanguageTitle = "Language"
    override val wizardLanguageBody =
        "English is the main language. You can switch to German at any time — here, or later " +
            "in Settings."
    override val wizardBrowserTitle = "The browser"
    override val wizardBrowserBody =
        "Type an address at the top. The bar always shows where you are; the arrow on the left " +
            "goes back.\n\n" +
            "The menu (⋮) has \"Open in browser\" for sign-ins, and \"Clear cookies\" to sign out."
    override val wizardExtractTitle = "Extracting"
    override val wizardExtractBody =
        "Let the model appear on screen first, then tap the round **Extract** button.\n\n" +
            "If that finds nothing, tap the chip at the top showing how many files were spotted. " +
            "It lists every model the page loaded — save one or all of them."
    override val wizardCompressedTitle = "Compressed models"
    override val wizardCompressedBody =
        "Many models are compressed (Draco, meshopt, KTX2). They look fine on the web but open " +
            "grey elsewhere.\n\n" +
            "ThreeD unpacks them automatically and keeps both: the original and an *unpacked* " +
            "copy that opens in Blender, Godot or any other program."
    override val wizardLoginTitle = "Signing in"
    override val wizardLoginBody =
        "Sites that need an account work normally. Google, Apple and Microsoft block sign-in " +
            "inside any app's browser by design — ThreeD opens those in your real browser " +
            "instead.\n\n" +
            "Come back afterwards and reload the page; you stay signed in."
    override val wizardFinishTitle = "You're set"
    override val wizardFinishBody =
        "Everything you just read is also under **Help**, along with a troubleshooting section " +
            "and a glossary.\n\n" +
            "A good first page is threejs.org/examples — it's already loaded in the Browser tab."

    // --- Messages from the extraction layer ---
    override val bridgeNotAModel = "Skipped: not a 3D model"
    override val bridgeExportNotGlb = "Export is not a valid GLB"
    override val bridgeExportIncomplete = "Scene export incomplete"
    override fun bridgeExportTooLargeFmt(limitMb: String) =
        "Export too large (limit $limitMb MB)"
    override fun bridgeModelTooLargeFmt(limit: String) =
        "Model exceeds the configured size limit ($limit)"
    override val bridgeLoginInBrowser =
        "Sign-in was opened in the browser. Come back to ThreeD after logging in " +
            "and reload the page."
    override val bridgeNeedsRealBrowser =
        "This page needs a real browser. Use \"Open in browser\" from the menu."
    override val bridgeLoadFailed = "Could not load the page"
    override fun bridgeLoadFailedFmt(detail: String) = "Could not load the page: $detail"
    override fun bridgeInvalidGeometryFmt(count: String) =
        "Invalid geometry: $count vertices"

    // --- Model oddities ---
    override val warnFixedMatrix =
        "An animated node has a fixed matrix instead of translation/rotation/scale — " +
            "the animation does not apply there."
    override val warnEmptyChannels = "One animation contains no channels"
    override fun warnEmptyChannelsCount(count: Int) =
        "$count animations contain no channels"
    override val warnMissingTargetNode =
        "An animation channel points to a node that does not exist"
    override fun warnMissingTargetNodeCount(count: Int) =
        "$count animation channels point to nodes that do not exist"
    override val warnSkinNoJoints = "A skin has no joints"
    override val warnSkinMissingJoint = "A skin points to a joint that does not exist"
    override val warnSkinNoBindPose =
        "A skin has no inverse bind matrices — joints stay in their rest pose"
    override val warningsTitle = "Oddities"
    override val resetFailedBody =
        "Reset did not work — the database is still open. Close the app and start it again."

    override fun bridgeGltfMissingSiblingsFmt(files: String) =
        "The glTF needs companion files that could not be loaded: $files"
    override fun bridgeSaveFailedFmt(reason: String) = "Saving failed: $reason"
    override val bridgeWebglBuildFailed =
        "No valid GLB could be built from the WebGL buffers"
    override fun bridgeWebglFailedFmt(reason: String) = "WebGL export failed: $reason"
    override val bridgeStageUnavailable =
        "This page has an older version of the export script. Reload the " +
            "page and start the export again."

    override fun bridgeSavedWithoutAnimationFmt(reason: String) =
        // Kapitel 162: Siehe StringsDe — der alte Satz behauptete einen
        // Animationsverlust auch bei fehlenden Metadaten.
        "File saved. Missing from the export: $reason"
    override val bridgeExportBusy = "Too many exports at once — please wait a moment"
    override val bridgeExportNotStarted = "The export could not be started"
    override fun bridgeExportChunkFailedFmt(reason: String) =
        "Transferring the export failed: $reason"
    override val bridgeNoBuffers =
        "No geometry has been recorded yet. Reload the page and rotate the " +
            "model once in the viewer so that it draws, then start the export " +
            "again."
    override val bridgeNoSceneFound =
        "No exportable scene found. Reload the page or use the detected models list."

    override fun bridgeWebglRepeatedDrawsFmt(count: Int) =
        if (count == 1) {
            "One part was drawn twice (a shadow or mirror pass). Both copies " +
                "lie exactly on top of each other: the file is larger than " +
                "needed, and the surface may flicker in the preview. Nothing " +
                "is missing."
        } else {
            "$count parts were drawn twice (shadow or mirror passes). The " +
                "copies lie exactly on top of each other: the file is larger " +
                "than needed, and the preview may flicker. Nothing is missing."
        }

    override val bridgeNoSurfacesFound =
        "The view draws points only, no surfaces. Points cannot be saved as a " +
            "triangle mesh — the model is there, it just has no surface. A " +
            "point-cloud export would be a separate feature."

    override val bridgeLostAnimationAndRigging =
        "Animations and rigging are missing from the export"
    override val bridgeLostAnimationsOnly =
        "Animations are missing from the export (rigging is kept)"
    override val bridgeLostRiggingOnly =
        "Rigging is missing from the export (animations are kept)"
    override val bridgeLostMaterialsOnly =
        "Materials are missing from the export — the model arrives grey"
    override val bridgeLostTexturesOnly =
        "Textures are missing from the export — the model arrives colourless"
    override val bridgeLostMorphsOnly =
        "Blendshapes (morph targets) are missing from the export"
    override val bridgeLostLightsOnly =
        "Lights are missing from the export — the scene arrives unlit"
    override val bridgeLostCamerasOnly =
        "Cameras are missing from the export — fixed views are lost"
    override val bridgeLostMetadataOnly =
        "Metadata (extras) is missing from the export — credits and extra details are lost"
    override fun bridgeWebglDroppedTrianglesFmt(count: Int) =
        "$count triangles are missing: they pointed at vertices that do not " +
            "exist in the buffer. The rest is complete."
    override fun bridgeWebglDroppedLinesFmt(count: Int) =
        "$count lines are missing: they pointed at vertices that do not " +
            "exist in the buffer. The rest of the wireframe is complete."
    override fun bridgeWebglSkippedMeshesFmt(count: Int) =
        "$count parts are missing: the scene has more meshes than can be " +
            "recorded in one pass. Reload the page and export again — or " +
            "save the model via network capture."
    override fun bridgeWebglSkippedPrimitivesFmt(count: Int) =
        // The counter counts VERTICES, not lines and not points (chapter 97).
        "$count points from the view are missing: each is a single vertex " +
            "and cannot be represented as a surface. Lines are carried over, " +
            "points are not. The model may be shown as a point cloud."
    override fun bridgeWebglNonFiniteFmt(count: Int) =
        if (count == 1) {
            "One value in the model was not a valid number (infinite or not " +
                "representable) and was set to 0. The model may look bent, " +
                "wrongly lit or wrongly textured as a result."
        } else {
            "$count values in the model were not valid numbers (infinite or " +
                "not representable) and were set to 0. The model may look " +
                "bent, wrongly lit or wrongly textured at those points."
        }
    override fun bridgeWebglSkinningDroppedFmt(count: Int) =
        if (count == 1) {
            "The model was prepared for skeletal animation: its joint indices " +
                "(JOINTS_0) and/or weights (WEIGHTS_0) were present in the " +
                "buffer but could not be carried over — without a skeleton a " +
                "half-filled mapping would have been wrong. What is saved is " +
                "the rigid pose."
        } else {
            // The counter counts ATTRIBUTES, not parts (chapter 96): one part
            // with a separate joint mapping and separate weights gave
            // `skinningDropped` 2, and the text claimed two parts.
            "$count bone attributes (joint indices and/or weights) could not " +
                "be carried over because the export contains no skeleton. " +
                "Without a skeleton a half-filled mapping would look wrong. " +
                "What is saved is the rigid pose."
        }
    override fun bridgeWebglDroppedAttributesFmt(count: Int) =
        if (count == 1) {
            "One kind of extra data (texture coordinates, normals, colours, " +
                "tangents or a second UV set) is missing: it was not present " +
                "for every part, and a half-filled layer would be wrong. The " +
                "model is plainer than the original at that point."
        } else {
            "$count kinds of extra data (texture coordinates, normals, " +
                "colours, tangents, second UV set) were not present for every " +
                "part and are missing. A half-filled layer would have been " +
                "wrong. The model is plainer than the original at those points."
        }
    override fun bridgeWebglDroppedBuffersFmt(count: Int, bytes: Int) =
        "The model is incomplete: $count buffers were not recorded " +
            "(limit 64 per pass), holding " +
            (if (bytes >= 1048576) "${bytes / 1048576} MB"
             else if (bytes >= 1024) "${bytes / 1024} KB"
             else "$bytes bytes") +
            ". The rest is saved."
    override fun bridgeWebglPayloadTruncatedFmt(bytes: Int) =
        "The model is incomplete: " +
            (if (bytes >= 1048576) "${bytes / 1048576} MB"
             else if (bytes >= 1024) "${bytes / 1024} KB"
             else "$bytes bytes") +
            " of geometry did not fit into one pass (limit 24 MB). The rest " +
            "is saved."
    override fun bridgeWebglInstancesFlattenedFmt(count: Int) =
        if (count == 1) {
            "One part was drawn more than once (instancing), and only one " +
                "copy is saved: how the shader places the copies is not in " +
                "the buffers."
        } else {
            "$count extra copies of parts were drawn, and only one copy per " +
                "part is saved: how the shader places the copies is not in " +
                "the buffers."
        }
    override fun bridgeWebglFilteredQuadsFmt(count: Int) =
        "$count full-screen faces were discarded: they are screen passes, " +
            "not parts. A flat model with four vertices would look the same."
    override val bridgeWebglTextureBlocked =
        "The texture could not be read: it comes from a foreign address and " +
            "the browser blocks the pixels. The model was saved without an image."
    override fun bridgeWebglCompressedTexturesFmt(count: Int) =
        "$count textures are in a GPU format (ASTC, ETC2 or S3TC). They cannot " +
            "be stored as an image without a decoder; the model was saved " +
            "without them."
    override val bridgeLostAnimationsAndMaterials =
        "Animations and materials are missing from the export"
    override fun bridgeWebglZeroNormalsFmt(count: Int) =
        if (count == 1) {
            "One surface normal was a zero vector and has no direction — " +
                "that spot is lit flat."
        } else {
            "$count surface normals were zero vectors and have no " +
                "direction — those spots are lit flat."
        }
    override fun bridgeWebglClampedColorsFmt(count: Int) =
        if (count == 1) {
            "One color value was outside 0 to 1 and was clamped. " +
                "The colors are now valid, but may be stronger than in the original."
        } else {
            "$count color values were outside 0 to 1 and were clamped. " +
                "The colors are now valid, but may be stronger than in the original."
        }
    override fun rendererGoneCrash() =
        "The system stopped the page. This happens with very large 3D " +
            "pages — please load it again."
    override fun rendererGoneMemory() =
        "Memory was full, so the system stopped the page. Close other apps " +
            "and load it again."

    override fun loadFailureOffline() =
        "No internet connection. Check Wi-Fi or mobile data and try again."
    override fun loadFailureHostNotFound() =
        "That address does not lead to a page. Check the spelling."
    override fun loadFailureConnection() =
        "The connection was refused. Sometimes a network filter blocks the " +
            "page — try again later."
    override fun loadFailureTimeout() =
        "The page took too long to answer. Try again."
    override fun loadFailureBadUrl() =
        "The address is not valid. Check the spelling."
    override fun loadFailureUnsupportedScheme() =
        "This app cannot load that address — it does not start with https."
    override fun loadFailureRedirectLoop() =
        "The page redirects endlessly. Open it in a browser to find the right " +
            "address."
    override fun loadFailureAuthentication() =
        "The page requires a sign-in that is not possible here. Open it in a " +
            "browser."
    override fun loadFailureTooManyRequests() =
        "The server rejected too many requests. Wait a moment and try again."

    override fun bridgeExportsAbandonedFmt(count: Int) =
        if (count == 1) {
            "The running export was cancelled when you left the browser. " +
                "Stay on the page until the model is in your library."
        } else {
            "$count exports were cancelled when you left the browser. " +
                "Stay on the page until the models are in your library."
        }
}
