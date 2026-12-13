# البولينج (فرع bowling-proto — تجريبي)

- `core/` منطق كريم (القواعد، النقاط، الكاميرا، الإعادة، البوت) — `core/tests` (874 فحص).
- `engine/` المحرك داخل التطبيق: Filament v1.81.2 للرسم + Jolt v5.7.0 للفيزياء، بواجهة C (`engine/include/bowling_engine.h`).
- `android/` جسر JNI لأندرويد. واجهة Swift في `ios/Majlisk/Sources/Bowling`.
- `tools/fetch_deps.sh [android] [ios]` يجيب Filament وJolt إلى `third_party/`.
- `tools/prepare_assets.sh` يجيب ملفات القاعات والأصوات من فرع `bowling-assets` إلى `build/app-assets/bowling/`.
- `tools/build_ios.sh [device] [simulator]` يبني `build/ios/BowlingEngine.xcframework`.
- `tools/optimize_glb.py` يحوّل خامات قاعات كريم إلى KTX2:
  `--mode hq` (UASTC بنفس الدقة، للجوالات القوية والمتوسطة) و `--mode lite` (ETC1S بدقة 1024/512، للجوالات الضعيفة).

ملفات فرع `bowling-assets`: `bowling/halls/{dark,violet,desert}_{hq,lite}.glb` و `bowling/audio/*.wav` (أسماء `docs/audio_manifest.json`).
