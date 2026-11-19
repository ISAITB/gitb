# HugeRTE language packs

Translations of the rich text editor's own texts (toolbar, menus, dialogs) for the Test Bed's built-in languages. They are
copied to the application's assets (`/hugerte/langs/`, see `angular.json`) and loaded by the editor component
(`components/editor`) according to the current language (`HUGERTE_LANGUAGES` in `common/languages.ts`).

Source: the language packs of the `hugerte-rails-langs` gem (version 1.20250515, MIT licence - see
`LICENSE.hugerte-rails-langs.txt`), which collects the community language packs that Tiny publishes for TinyMCE 6
(https://www.tiny.cloud/get-tiny/language-packages/), HugeRTE's origin. HugeRTE itself ships no language packs.
Some packs may be incomplete (missing texts are shown in English).

- `mt.js` (Maltese) and `pt_PT.js` (European Portuguese) are Test Bed translations, as no upstream pack exists for them
  (`pt_PT` was derived from the upstream `pt_BR` pack, MIT). Both are pending a native review.
- Only the packs of the built-in languages are included.
- The upstream packs predate the HugeRTE version in use: the Test Bed added the texts they lack to every pack (the
  templates `Text color {0}`, `Background color {0}`, `Alignment {0}`, `Block {0}`, `Font {0}`, `Font size {0}`,
  `Format {0}`, `Saturation {0}%, Brightness {1}%`, and `Reveal or hide additional toolbar items`, `UPPER CASE`,
  `lower case`, `Capitalize Each Word`, `Capitalize first word`). After upgrading HugeRTE, check again for texts that
  the editor translates but the packs do not contain (they are shown in English).
