# Marked as made with AI

How FFmpeg GUI marks what AI made, and what those marks say. The [README](../README.md) has the short version.

When a file holds what an AI model made (a dub's voice, a picture the magic eraser changed), FFmpeg GUI says so inside it, in a form programs can read and detect, as the EU AI Act asks ([Regulation (EU) 2024/1689](https://eur-lex.europa.eu/eli/reg/2024/1689/oj), Article 50(2)).

## What is written

**A mark that cannot be seen or heard**, in the sound and the picture themselves: [AudioSeal](https://github.com/facebookresearch/audioseal) (Meta, MIT) on every voice a model says, and again on the whole sound of a file a dub is heard in (mixed with music and effects, a voice's own mark sinks under them), [TrustMark](https://github.com/adobe/trustmark) (Adobe, MIT) on every picture the magic eraser changes, written as they are made and read back before they are kept; what was made before them gets them at export. It holds through compression and resizing.

**And the metadata**: IPTC's [Digital Source Type](https://cv.iptc.org/newscodes/digitalsourcetype/) in the file's XMP, and tags of its own (`AI_GENERATED`, `DIGITAL_SOURCE_TYPE`) where the format has them. The marks are written after FFmpeg, so neither the metadata settings nor a command written by hand can leave them out; a format with no place for them (BMP, for example) is not written.

## What is not marked

Subtitles, transcripts, translations, subject cut-outs and stem separation are not marked: they do not make anything that passes for real.

## Before the dub and the magic eraser

The files of the invisible marks are imported before the models that make voices and pictures (the dub's and the magic eraser's): without them none of those can be imported, and none stays on the phone.

The other smart features (subtitles, transcripts, translation, cut-out, stems) make nothing that is marked, so they work without them; until the marks are set up, the dub and the magic eraser are greyed out in Settings > Smart features.

## Checking a file

A file can be checked from the home ("Check a file for AI"): a picture, a sound or a video. The app looks for both marks, the metadata and the invisible one (TrustMark in a picture, AudioSeal in a voice, so a dub is found), on your phone. It finds only these marks, the ones it writes itself: a file without them may still have been made with AI.

## What the marks say about you

The marks say only that a file was made with AI ("AI-generated voice", "AI-generated inpainting"; the invisible marks carry a fixed payload, the same for everyone): not which model or voice, not which app, no date, nothing about you or your phone, nothing random. They are the same in every file of every user: they are **made to carry no fingerprint of any kind**, so as not to tell one file, phone or person from another.

That the marks carry nothing more can be checked only so far: the invisible ones come from neural models that nobody can fully see into, so no one can prove that a mark holds nothing beyond its bits, or that it does not tell which version of the models or of the app wrote it. The marks also say that a file was made with software that marks this way, which says more while few people use it.

## What the rest of a file says about you

A file tells more about itself than its marks: the place and the phone in its metadata (kept unless you choose "Remove sensitive"), the names and settings of the encoders FFmpeg writes, its dates, what it shows. Worth knowing whenever your privacy matters, before you share a file.

**Please do not remove these marks** from the files you share: they tell people what was not recorded.
