from pathlib import Path
import xml.etree.ElementTree as ET
import shutil

root = Path("android")
manifest = root / "app/src/main/AndroidManifest.xml"
java_dir = root / "app/src/main/java/com/apita/alerta"
java_dir.mkdir(parents=True, exist_ok=True)
for name in ["MainActivity.java", "ApitaTrackingPlugin.java", "ApitaTrackingService.java"]:
    shutil.copy2(Path("native") / name, java_dir / name)

ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
A = "{http://schemas.android.com/apk/res/android}"
tree = ET.parse(manifest)
app = tree.getroot()
permissions = [
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_LOCATION",
    "android.permission.POST_NOTIFICATIONS",
    "android.permission.SEND_SMS"
]
existing = {e.get(A+"name") for e in app.findall("uses-permission")}
for permission in permissions:
    if permission not in existing:
        ET.SubElement(app, "uses-permission", {A+"name": permission})
application = app.find("application")
service_name = "com.apita.alerta.ApitaTrackingService"
if not any(e.get(A+"name") == service_name for e in application.findall("service")):
    ET.SubElement(application, "service", {
        A+"name": service_name,
        A+"enabled": "true",
        A+"exported": "false",
        A+"foregroundServiceType": "location"
    })
tree.write(manifest, encoding="utf-8", xml_declaration=True)
print("Manifesto e classes Android configurados.")
