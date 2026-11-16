# HugeRTE language packs

Translations of the rich text editor's own texts (toolbar, menus, dialogs) for the Test Bed's built-in languages. They are
copied to the application's assets (`/hugerte/langs/`, see `angular.json`) and loaded by the editor component
(`components/editor`) according to the current language (`HUGERTE_LANGUAGES` in `common/languages.ts`).

Source: the language packs of the `hugerte-rails-langs` gem (version 1.20250515, MIT licence - see
`LICENSE.hugerte-rails-langs.txt`), which collects the community language packs that Tiny publishes for TinyMCE 6
(https://www.tiny.cloud/get-tiny/language-packages/), HugeRTE's origin. HugeRTE itself ships no language packs.
Some packs may be incomplete (missing texts are shown in English).

- Maltese (`mt`) has no pack: the editor is shown in English.
- The Portuguese pack (`pt_BR`) is Brazilian Portuguese, used for `pt` as no European Portuguese pack is available.
- Only the packs of the built-in languages are included.
