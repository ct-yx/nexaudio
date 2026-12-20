# NexAudio third-party notices

## Project license and legal boundary

Original project code is released under [GPL-3.0-or-later](LICENSE). The complete use, privacy, reverse-engineering, feedback, warranty, and liability terms are in [docs/LEGAL.md](docs/LEGAL.md) and [docs/LEGAL_EN.md](docs/LEGAL_EN.md). These documents do not replace the license text or any third-party notice below.

## OpenFreebuds

This repository contains a versioned reference snapshot of the upstream [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds) project at commit `249cf68a0fe46431bcccd6a7432c44db3649942c`:

```text
reference/openfreebuds/
```

The snapshot is licensed under the GNU General Public License, version 3 (GPL-3.0). The complete upstream license text is retained at:

```text
reference/openfreebuds/LICENSE
```

The snapshot is included for protocol, device-model, and handler research. It is not part of the Android Gradle source sets, is not compiled into the APK, and is not loaded by the application at runtime. The Android implementation is maintained as a separate Kotlin implementation; see [docs/UPSTREAM_OPENFREEBUDS.md](docs/UPSTREAM_OPENFREEBUDS.md) for the source mapping and update procedure.

If this repository later copies, compiles, links, or distributes identifiable OpenFreebuds code beyond the reference snapshot, the licensing, modification-marking, corresponding-source, and other GPL-3.0 obligations must be reviewed again before distribution.

## prism_ui

The Flutter presentation module depends on [prism_ui](https://github.com/chen08209/prism_ui) version `0.1.3`:

```text
flutter_ui/pubspec.yaml
```

`prism_ui` is licensed under the GNU General Public License, version 3 (GPL-3.0). Its license and source notices are available in the package repository at [LICENSE](https://github.com/chen08209/prism_ui/blob/0.1.3/LICENSE) and [NOTICE](https://github.com/chen08209/prism_ui/blob/0.1.3/NOTICE). The package notice also identifies adapted code under Apache-2.0, MIT, and BSD-3-Clause licenses; those notices remain part of the dependency and must accompany redistributed builds.

## Other assets

The Android app also includes third-party ANC icons. Their attribution is shown in the in-app Settings > Other credits section and in the localized I18n entries. These assets are separate from the OpenFreebuds GPL-3.0 snapshot.

## OpenPeats protocol reference

The SoundPEATS H3 protocol adapter is an independent Kotlin implementation based on public
protocol facts and test vectors documented by OpenPeats (https://github.com/Wasabules/OpenPeats),
commit 3d029db5cfc3c5ba86aaf18653fd27cfc94d40af. OpenPeats is MIT licensed. This repository does
not copy its Android UI, transport class, or source files. The applicable MIT notice is retained
here:

Copyright (c) Wasabules and OpenPeats contributors
Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files, to deal in the Software
without restriction, including without limitation the rights to use, copy,
modify, merge, publish, distribute, sublicense, and/or sell copies of the Software.

The H3 implementation remains marked as awaiting Android real-device validation. OpenPeats
research evidence does not by itself prove compatibility of this application build.

## EdifierCtrl protocol reference

The Edifier W820NB / W820NB Double Gold / W200BT Plus adapter is an independent Kotlin
implementation based on the public frame format, command vectors and model profiles documented
by [EdifierCtrl](https://github.com/azazo1/EdifierCtrl), commit 46311a244fb8149708079b253fd04b1aeef66c8c (MIT License). This
repository does not copy EdifierCtrl source or its Rust crates. The adapter keeps the Edifier
AA/BB/CC codec, service-record RFCOMM endpoint and model capability filtering in
app/src/main/java/com/freebuds/controller/adapter/edifier/.

Copyright (c) EdifierCtrl contributors
Permission is hereby granted, free of charge, to any person obtaining a copy of this software
and associated documentation files, to deal in the Software without restriction, including
without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense,
and/or sell copies of the Software, subject to including the copyright and permission notice.

The Edifier adapter is code-complete for the documented protocol boundary but is awaiting
Android real-device connection and read-back validation. The EdifierCtrl research evidence alone
does not prove compatibility of this application build.

## QCY / OpenQCY protocol reference

The QCY BLE adapter is an independent Kotlin implementation based on the MIT-licensed OpenQCY client
and the public Quicky protocol description. No Quicky source is copied. The QCY adapter remains
experimental until an Android device report confirms GATT connection, read-back and reconnect behavior.

## OPPO / OnePlus / realme protocol reference

The OnePlus Buds 4 experimental adapter is an independent Kotlin implementation based on the public
protocol description in QuickBuds, commit 0ed4120e9397742774988ba9845e2cdd127dc9c4. QuickBuds is
licensed under GPL-3.0-or-later. This repository does not copy QuickBuds source, UI, or model data;
it only uses protocol facts from the public documentation. The adapter is limited to the documented
OnePlus Buds 4 profile and awaits Android real-device read-back validation.
