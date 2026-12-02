from pathlib import Path
import xml.etree.ElementTree as ET

root = Path("android/app/src/main")
manifest = root / "AndroidManifest.xml"
if not manifest.exists():
    raise SystemExit("AndroidManifest.xml não encontrado")
ET.register_namespace("android", "http://schemas.android.com/apk/res/android")
tree = ET.parse(manifest)
m = tree.getroot()
a = "{http://schemas.android.com/apk/res/android}"
permissions = [
 "android.permission.ACCESS_FINE_LOCATION",
 "android.permission.ACCESS_COARSE_LOCATION",
 "android.permission.FOREGROUND_SERVICE",
 "android.permission.FOREGROUND_SERVICE_LOCATION",
 "android.permission.POST_NOTIFICATIONS",
 "android.permission.SEND_SMS",
 "android.permission.WAKE_LOCK"
]
existing = {x.get(a+"name") for x in m.findall("uses-permission")}
for p in permissions:
    if p not in existing:
        ET.SubElement(m, "uses-permission", {a+"name":p})
app = m.find("application")
if app is None:
    raise SystemExit("Elemento application não encontrado")
services = [x for x in app.findall("service") if x.get(a+"name")==".ApitaTrackingService"]
if not services:
    ET.SubElement(app, "service", {a+"name":".ApitaTrackingService", a+"exported":"false", a+"foregroundServiceType":"location"})
tree.write(manifest, encoding="utf-8", xml_declaration=True)
pkg = Path("android/app/src/main/java/com/apita/alerta")
pkg.mkdir(parents=True, exist_ok=True)
for name in ["MainActivity.java","ApitaTrackingPlugin.java","ApitaTrackingService.java"]:
    source=Path("native")/name
    if not source.exists(): raise SystemExit(f"Ficheiro em falta: {source}")
    (pkg/name).write_text(source.read_text(encoding="utf-8"),encoding="utf-8")
print("Classes Java copiadas e permissões Android configuradas.")
