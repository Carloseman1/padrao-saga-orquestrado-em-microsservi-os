# Certificados extras para os containers

Em redes com proxy que inspeciona o HTTPS, o proxy troca o certificado dos sites pelo dele. O navegador confia, porque o certificado raiz da rede está instalado no sistema, mas o Java dentro dos containers não, e as chamadas externas (como a consulta de CEP do usuario-service) falham com `PKIX path building failed`.

Coloque aqui o certificado raiz da sua rede, em formato PEM e com extensão `.crt`. Ao subir, o usuario-service importa os arquivos desta pasta para a lista de certificados confiáveis do Java (recurso `USE_SYSTEM_CA_CERTS` da imagem eclipse-temurin).

Os arquivos desta pasta não vão para o Git: cada máquina usa o certificado da própria rede. Fora de uma rede com proxy, deixe a pasta vazia.

Para exportar um certificado raiz instalado no Windows (PowerShell), troque `NOME DO CERTIFICADO` pelo nome que aparece no certificado da sua rede:

```powershell
$c = Get-ChildItem Cert:\LocalMachine\Root, Cert:\CurrentUser\Root | Where-Object { $_.Subject -like '*NOME DO CERTIFICADO*' } | Select-Object -First 1
"-----BEGIN CERTIFICATE-----`n" + [Convert]::ToBase64String($c.RawData, 'InsertLineBreaks') + "`n-----END CERTIFICATE-----" | Set-Content -Encoding ascii certificados\raiz-da-rede.crt
```
