The original Circular 3.2.0 APK embeds nine SF Pro Rounded OTF subsets here:

  SF-Pro-Rounded-Black.otf       (53,488 bytes)
  SF-Pro-Rounded-Bold.otf        (58,472 bytes)
  SF-Pro-Rounded-Heavy.otf       (59,548 bytes)
  SF-Pro-Rounded-Light.otf       (58,644 bytes)
  SF-Pro-Rounded-Medium.otf      (57,580 bytes)
  SF-Pro-Rounded-Regular.otf     (49,620 bytes)
  SF-Pro-Rounded-Semibold.otf    (58,352 bytes)
  SF-Pro-Rounded-Thin.otf        (58,020 bytes)
  + one more Ultralight weight used by the "status_font_source" selector

These fonts are copyrighted by Apple Inc. and are NOT redistributed in this
rebuild. ConfigProvider.openFile() resolves "fonts/<source>.otf" from this
directory; if a file is absent the renderer falls back to the platform's
sans-serif-rounded typeface. To restore pixel-identical text rendering, copy
the licensed font files from your own copy of the original APK into this
folder.
