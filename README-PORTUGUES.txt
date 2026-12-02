APITA ALERTA — PACOTE RECONSTRUÍDO

ESTRUTURA OBRIGATÓRIA
- index.html
- package.json
- capacitor.config.json
- src/main.js
- src/style.css
- native/MainActivity.java
- native/ApitaTrackingPlugin.java
- native/ApitaTrackingService.java
- scripts/configure-android.py
- .github/workflows/android.yml

IMPORTANTE
1. Envia TODOS os ficheiros mantendo exatamente as pastas.
2. Não coloques MainActivity.java, ApitaTrackingPlugin.java ou ApitaTrackingService.java na raiz.
3. O index.html principal fica na raiz. Não uses um index.html dentro de .github/workflows.
4. Depois de fazer commit, abre Actions e acompanha "APITA ALERTA Android APK".
5. Se a compilação terminar com sucesso, abre o resultado e descarrega o artefacto APITA-ALERTA-APK.

FUNÇÕES
- Pesquisa de destinos em Angola via OpenStreetMap/Nominatim.
- Seleção de destino no mapa.
- Cálculo de rota via OSRM, com estimativa em linha reta se o serviço de rota falhar.
- GPS com Capacitor.
- Até 5 contactos locais.
- Serviço Android em primeiro plano para monitorização.
- Deteção de chegada num raio aproximado de 35 metros (sujeita à precisão do GPS).
- Contagem de 5 minutos após deteção de chegada.
- Tentativa de SMS automático se a monitorização não for terminada.
- SOS manual abre a aplicação de SMS para confirmação.

LIMITAÇÕES E TESTES
Este pacote foi reconstruído e a estrutura dos ficheiros foi verificada, mas ainda não foi compilado nem testado num telefone Android real.
Testa primeiro com um número teu. SMS pode consumir saldo e depende de permissões, SIM, rede e operador. O estado do sistema indica tentativa de envio, não confirmação de entrega.
A localização pode falhar em túneis, edifícios, locais com sinal GPS fraco ou devido às restrições de bateria do fabricante. Não uses como substituto de um sistema de emergência certificado.
