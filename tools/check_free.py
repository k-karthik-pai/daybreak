"""Guard against reintroducing common ad, paywall or purchase SDKs."""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

root = Path(__file__).resolve().parents[1]
manifest = ET.parse(root / "android/app/src/main/AndroidManifest.xml")
requested = {p.get("{http://schemas.android.com/apk/res/android}name")
             for p in manifest.findall("uses-permission")}
issues = sorted(requested & {"android.permission.INTERNET", "com.android.vending.BILLING",
                             "com.google.android.gms.permission.AD_ID"})
blocked = re.compile(r"com\.android\.billingclient|play-services-ads|admob|revenuecat|GoogleMobileAds|"
                     r"AppLovin|import\s+StoreKit|firebase-analytics|facebook-android-sdk|"
                     r"UnityAds|Purchases\.shared|PaywallView|appsflyer", re.I)
sources = [root/"android/app/build.gradle", root/"ios/project.yml"]
sources.extend((root/"android/app/src/main").rglob("*.java"))
sources.extend((root/"ios/Daybreak").rglob("*.swift"))
for source in sources:
    if blocked.search(source.read_text(encoding="utf8")):
        issues.append(str(source.relative_to(root)))
if issues:
    sys.exit("Review advertising, analytics, network or payment integration: " + ", ".join(issues))
print("No blocked permissions or known ad, analytics or billing libraries found in the checked sources.")
