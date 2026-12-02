APITA ALERTA — PACOTE DE TESTE

ESTRUTURA
- index.html e src/main.js: interface e lógica da aplicação.
- native/: plugin Capacitor e serviço Android nativo.
- scripts/configure-android.py: instala as classes e permissões no projeto Android gerado.
- .github/workflows/android.yml: compila o APK através do GitHub Actions.

COMO COLOCAR NO GITHUB
1. Faz cópia de segurança do repositório atual.
2. Extrai este ZIP.
3. Envia todos os ficheiros e pastas para a raiz do repositório APITA, mantendo os caminhos.
4. Confirma que o workflow está em .github/workflows/android.yml.
5. Abre Actions e executa "APITA ALERTA Android APK".
6. Se a compilação terminar com sucesso, abre o artefacto APITA-ALERTA-APK e descarrega o APK.

COMO TESTAR NO TELEFONE
1. Instala o APK.
2. Abre a aplicação e autoriza localização e SMS quando solicitado.
3. Regista pelo menos um número de teste que controles.
4. Ativa GPS, escolhe um destino próximo e calcula a rota.
5. Inicia viagem protegida.
6. Testa primeiro a chegada com um destino próximo e confirma que aparece o período de 5 minutos.
7. Termina a monitorização antes de acabar o período para confirmar que não há SMS.
8. Só depois de validar, faz um teste controlado do alerta automático com um número teu.

IMPORTANTE
- O envio automático de SMS usa o serviço de SMS do Android e pode consumir saldo/plano.
- O envio pode falhar se não houver SIM, rede, saldo, permissão SEND_SMS ou se o operador bloquear SMS.
- O SMS automático não abre a aplicação de mensagens para pedir confirmação. Por isso, testa apenas com números teus e com conhecimento dos destinatários.
- Android pode limitar permissões e execução em segundo plano conforme fabricante e definições de bateria.
- O serviço usa uma notificação persistente durante a viagem.
- O mapa e a pesquisa de destinos necessitam de Internet.
- Se o serviço for encerrado à força pelo sistema ou o telefone for desligado, não é possível garantir o envio.
- A chegada é detetada com GPS dentro de 35 metros, com três leituras de precisão até 40 metros. Em locais com GPS fraco, a chegada pode demorar ou não ser detetada.
- A rota OSRM é uma estimativa rodoviária e a alternativa em linha reta é identificada como tal.
- Este pacote é uma primeira versão técnica para testes. Não se deve afirmar que está sem erros antes de compilar e testar em dispositivos reais.
