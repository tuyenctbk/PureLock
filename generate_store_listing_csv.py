import csv
import re
import sys

# Complete translations for Google Play Store Listing (PureLock)
# Strict Google Play Console Constraints & ASO:
# - Title <= 30 chars (includes factual "No Ads" / zero-ads message, NO "Free"/"Best"/"#1"/"Top"/emojis/ALL CAPS)
# - Short Description <= 80 chars
# - Full Description <= 4000 chars (Must include AccessibilityService API Disclosure)
# - Policy Truthfulness: Zero ads, zero analytics/telemetry SDKs, zero cloud accounts,
#   100% local on-device encrypted storage (do NOT claim "no Internet permission" since
#   optional Google Play Billing supporter donations declare BILLING).

listings = [
    {
        "locale": "en-US",
        "language": "English (United States)",
        "title": "PureLock: App Lock, No Ads",
        "short_desc": "Offline App Lock, AES-256 Vault, 2FA & Photo Locker. Zero ads, zero cloud.",
        "full_desc": """PureLock is an offline privacy suite, app locker, and AES-256 encrypted vault built to protect your apps, passwords, 2FA codes, private photos, and notes strictly on your device. Powered by SQLCipher AES-256 and hardware-backed Android Keystore encryption, PureLock runs locally with zero ads, zero telemetry, and zero cloud accounts.

🔒 CORE SECURITY & PRIVACY FEATURES:
• App Shield (App Lock) & Schedules: Lock banking, social, gallery, or system apps with PIN, 3×3 Pattern (invisible trail), 4-Quadrant Knock Code, or Biometrics (Fingerprint / Face Unlock). Set per-app time windows, active days, Randomized Keypad Scramble, and re-lock grace periods.
• Hardware-Encrypted Password Vault & 2FA: Store logins, cards, secure notes, and live 30-second 2FA TOTP codes (with offline otpauth:// QR transfer) in a SQLCipher AES-256 database wrapped by Android Keystore TEE. Includes Password Entropy & Reuse Audit, Per-Entry Password History with 1-tap rollback, Pinning, Favorites, and configurable Trash auto-purge (7–90 days).
• Encrypted Private Photo Vault: Hide sensitive photos and documents via Android Photo Picker with zero storage permissions. Encrypted locally with AES-256-GCM (.nomedia hidden) and viewed in an interactive pinch-to-zoom lightbox.
• Active Anti-Tamper & Stealth Decoys: Brute-force progressive cooldowns, app-wide screenshot & Recents blocking (FLAG_SECURE), working Calculator disguise, Fake Crash dialog, Shake-to-Lock gesture, and Panic Duress PIN.
• Intruder Capture & SHA-256 Audit: Logs failed unlock attempts locally with a SHA-256 Cryptographic Vault Integrity Audit and CSV security log export.
• Offline Autofill, CSV Migration & .plk Backups: Master-locked Android Autofill Service with save/update detection, offline CSV import (Chrome, Bitwarden, 1Password), PIN-gated Chrome/Bitwarden/JSON export, AES-256-GCM .plk backups (PBKDF2-HMAC-SHA256) with dry-run backup verifier, Quick Settings tiles, Home Widget, and Android TV support.

🛡️ 100% LOCAL PRIVACY GUARANTEE:
No ads, no analytics or crash-reporting SDKs, no Advertising ID, and no cloud servers. Your vault, photos, schedules, and logs stay strictly on your device.

────────────────────────────────────────
ACCESSIBILITY SERVICE API USAGE & DISCLOSURE
────────────────────────────────────────
PureLock uses the AccessibilityService API strictly to provide its core App Lock (App Shield) feature.

• How it is used: PureLock monitors window state change events (TYPE_WINDOW_STATE_CHANGED) in real time solely to detect when a user-protected application is opened in the foreground. Once detected, PureLock immediately presents a secure PIN, Pattern, Knock Code, or Biometric lock overlay to prevent unauthorized access.
• Privacy & Data Protection: PureLock DOES NOT read, capture, or access user screen content, keystrokes, passwords, or personal messages (canRetrieveWindowContent is disabled).
• Zero Data Collection: PureLock does not collect, upload, or transmit your personal vault data, app usage, or credentials.

Accessibility service permission is optional and only requested when you choose to protect applications with App Shield. It can be enabled or disabled anytime in your device's Accessibility Settings."""
    },
    {
        "locale": "es-419",
        "language": "Spanish (Latin America)",
        "title": "PureLock: Bloqueo Sin Anuncios",
        "short_desc": "Bloqueo de apps offline, bóveda AES-256, 2FA y fotos. Sin anuncios ni nube.",
        "full_desc": """PureLock es una suite de privacidad sin anuncios, bloqueador de aplicaciones y bóveda cifrada offline para proteger tus apps, contraseñas, códigos 2FA, fotos privadas y notas en tu dispositivo con SQLCipher AES-256 y Android Keystore.

🔒 FUNCIONES PRINCIPALES:
• Escudo de Apps (App Shield) y Horarios: Protege cualquier app con PIN, Patrón 3×3 (trazo invisible), Código Knock de 4 cuadrantes o Biometría. Configura horarios por app, teclado aleatorio y periodo de gracia.
• Bóveda Cifrada, 2FA e Historial: Guarda contraseñas, notas, tarjetas y códigos 2FA TOTP en vivo (con QR otpauth:// offline) en SQLCipher AES-256 y Android Keystore AES-256-GCM. Incluye análisis de entropía, historial de contraseñas con reversión en un toque y papelera configurable.
• Bóveda de Fotos Privadas: Oculta fotos e identificaciones mediante Android Photo Picker sin permisos de almacenamiento, cifradas con AES-256-GCM (.nomedia).
• Defensa Activa y Camuflaje: Enfriamiento progresivo contra fuerza bruta, bloqueo de capturas (FLAG_SECURE), Calculadora funcional, error falso, agitar para bloquear y PIN de coacción (Duress).
• Registro de Intrusos y Auditoría SHA-256: Registra intentos fallidos localmente, verifica integridad SHA-256 y exporta registros CSV.
• Autocompletado, Migración CSV y Copias .plk: Autofill offline autenticado, importación CSV (Chrome, Bitwarden, 1Password), exportación CSV/JSON protegida por PIN, copias cifradas AES-256-GCM (.plk) con verificador, widget y Android TV.

🛡️ GARANTÍA DE PRIVACIDAD LOCAL:
Sin anuncios, sin telemetría ni rastreadores, sin ID de publicidad y sin cuentas en la nube. Tu bóveda y registros nunca salen de tu dispositivo.

────────────────────────────────────────
USO Y DIVULGACIÓN DE LA API DE ACCESIBILIDAD
────────────────────────────────────────
PureLock utiliza la API de AccessibilityService estrictamente para proporcionar su función principal de Bloqueo de Aplicaciones (App Shield).

• Cómo se utiliza: PureLock monitorea eventos de cambio de ventana (TYPE_WINDOW_STATE_CHANGED) exclusivamente para detectar cuándo se abre una app protegida en primer plano y mostrar de inmediato la pantalla de bloqueo seguro (PIN, Patrón, Knock o Biometría).
• Privacidad y Seguridad: PureLock NO lee, captura ni accede al contenido de la pantalla, pulsaciones de teclas, contraseñas ni mensajes personales (canRetrieveWindowContent desactivado).
• Cero recolección de datos: PureLock no recopila, sube ni transmite tu bóveda, actividad de apps ni credenciales.

Este permiso es opcional, solo se solicita al activar App Shield y puede habilitarse o desactivarse en cualquier momento desde Ajustes de Accesibilidad."""
    },
    {
        "locale": "es-ES",
        "language": "Spanish (Spain)",
        "title": "PureLock: Bloqueo Sin Anuncios",
        "short_desc": "Bloqueo de apps offline, bóveda AES-256, 2FA y fotos. Sin anuncios ni nube.",
        "full_desc": """PureLock es una suite de seguridad sin anuncios, bloqueador de apps y bóveda cifrada offline para proteger tus aplicaciones, contraseñas, códigos 2FA, fotos privadas y notas en local mediante SQLCipher AES-256 y Android Keystore.

🔒 FUNCIONES PRINCIPALES:
• Escudo de Apps (App Shield) y Horarios: Bloquea apps con PIN, Patrón 3×3 (trazo invisible), Código Knock de 4 cuadrantes o Biometría, con horarios personalizados, teclado aleatorio y periodo de gracia.
• Bóveda Cifrada, 2FA e Historial: Almacena contraseñas, notas, tarjetas y códigos 2FA TOTP en vivo (con visor QR otpauth:// offline) en SQLCipher AES-256 y Android Keystore AES-256-GCM. Con auditoría de contraseñas, historial por entrada con reversión y papelera autopurgable.
• Bóveda de Fotos Privadas: Protege fotos y documentos con Android Photo Picker sin permisos de almacenamiento, cifrados localmente con AES-256-GCM (.nomedia).
• Protección Activa y Señuelos: Bloqueo progresivo ante intentos fallidos, protección contra capturas (FLAG_SECURE), Calculadora funcional, fallo falso, agitar para bloquear y PIN de coacción (Duress).
• Captura de Intrusos y Auditoría SHA-256: Registra accesos fallidos en local, verifica integridad SHA-256 y exporta registros CSV.
• Autocompletado, CSV y Copias .plk: Autofill offline autenticado, importación CSV (Chrome, Bitwarden, 1Password), exportación CSV/JSON con PIN, copias cifradas .plk con verificador, widget y Android TV.

🛡️ GARANTÍA DE PRIVACIDAD LOCAL:
Sin anuncios, sin telemetría ni rastreo y sin cuentas en la nube. Tu bóveda cifrada, fotos y registros nunca abandonan tu dispositivo.

────────────────────────────────────────
USO Y DIVULGACIÓN DE LA API DE ACCESIBILIDAD
────────────────────────────────────────
PureLock utiliza la API de AccessibilityService estrictamente para ofrecer su función principal de Bloqueo de Aplicaciones (App Shield).

• Cómo se utiliza: PureLock supervisa los eventos de cambio de ventana (TYPE_WINDOW_STATE_CHANGED) únicamente para detectar cuándo se abre una app protegida y mostrar al instante el bloqueo seguro (PIN, Patrón, Knock o Biometría).
• Privacidad y Seguridad: PureLock NO lee, captura ni accede al contenido de la pantalla, pulsaciones, contraseñas ni mensajes personales (canRetrieveWindowContent desactivado).
• Cero recopilación de datos: PureLock no recopila, sube ni transmite tus datos cifrados, actividad de apps ni credenciales.

Este permiso es opcional y solo se solicita al proteger apps con App Shield. Puedes activarlo o desactivarlo cuando quieras en Ajustes de Accesibilidad."""
    },
    {
        "locale": "pt-BR",
        "language": "Portuguese (Brazil)",
        "title": "PureLock: Bloqueio Sem Anúncio",
        "short_desc": "Bloqueio offline, cofre AES-256, 2FA e fotos. Sem anúncios ou nuvem.",
        "full_desc": """PureLock é um pacote de privacidade sem anúncios, bloqueador de apps e cofre criptografado offline para proteger aplicativos, senhas, códigos 2FA, fotos privadas e notas no seu aparelho com SQLCipher AES-256 e Android Keystore.

🔒 RECURSOS PRINCIPAIS:
• App Shield (Bloqueio de Apps) e Horários: Proteja apps com PIN, Padrão 3×3 (trilha invisível), Knock Code de 4 quadrantes ou Biometria. Configure horários por app, teclado embaralhado e tempo de carência.
• Cofre Criptografado, 2FA e Histórico: Guarde senhas, notas, cartões e códigos 2FA TOTP ao vivo (com QR otpauth:// offline) em SQLCipher AES-256 e Android Keystore AES-256-GCM. Inclui auditoria de entropia, histórico de senhas com reversão em 1 toque e lixeira configurável.
• Cofre de Fotos Privadas: Oculte fotos e documentos via Android Photo Picker sem permissões de armazenamento, cifrados localmente em AES-256-GCM (.nomedia).
• Defesa Ativa e Disfarces: Bloqueio progressivo contra força bruta, proteção contra capturas de tela (FLAG_SECURE), Calculadora funcional, falha falsa, agitar para bloquear e PIN de coação (Duress).
• Registro de Intrusos e Auditoria SHA-256: Registra tentativas inválidas localmente, verifica integridade SHA-256 e exporta CSV.
• Preenchimento Automático, CSV e Backup .plk: Autofill offline autenticado, importação CSV (Chrome, Bitwarden, 1Password), exportação CSV/JSON com PIN, backups .plk AES-256-GCM com verificador, widget e Android TV.

🛡️ PRIVACIDADE 100% LOCAL:
Sem anúncios, sem telemetria ou rastreamento e sem contas na nuvem. Seu cofre cifrado e registros nunca saem do dispositivo.

────────────────────────────────────────
USO E DIVULGAÇÃO DA API ACCESSIBILITYSERVICE
────────────────────────────────────────
O PureLock utiliza a API AccessibilityService estritamente para fornecer sua função principal de Bloqueio de Aplicativos (App Shield).

• Como é utilizado: O PureLock monitora eventos de alteração de janela (TYPE_WINDOW_STATE_CHANGED) exclusivamente para detectar quando um app protegido é aberto em primeiro plano e exibir imediatamente a tela de bloqueio seguro (PIN, Padrão, Knock ou Biometria).
• Privacidade e Proteção de Dados: O PureLock NÃO lê, captura ou acessa conteúdo da tela, digitação, senhas ou mensagens pessoais (canRetrieveWindowContent desativado).
• Zero Coleta de Dados: O PureLock não coleta, envia nem transmite dados do cofre, uso de apps ou credenciais.

A permissão é opcional, solicitada apenas ao ativar o App Shield, e pode ser alterada a qualquer momento nas Configurações de Acessibilidade."""
    },
    {
        "locale": "pt-PT",
        "language": "Portuguese (Portugal)",
        "title": "PureLock: Bloqueio Sem Anúncio",
        "short_desc": "Bloqueio offline, cofre AES-256, 2FA e fotos. Sem anúncios ou nuvem.",
        "full_desc": """PureLock é uma suite de privacidade sem anúncios, bloqueio de aplicações e cofre encriptado offline para proteger apps, palavras-passe, códigos 2FA, fotos privadas e notas com SQLCipher AES-256 e Android Keystore.

🔒 FUNCIONALIDADES PRINCIPAIS:
• Bloqueio de Aplicações (App Shield) e Horários: Proteja aplicações com PIN, Padrão 3×3 (trilho invisível), Código Knock de 4 quadrantes ou Biometria, com horários por app, teclado aleatório e período de tolerância.
• Cofre Encriptado, 2FA e Histórico: Guarde palavras-passe, notas, cartões e 2FA TOTP em direto (com QR otpauth:// offline) em SQLCipher AES-256 e Android Keystore AES-256-GCM. Inclui auditoria de entropia, histórico de palavras-passe com reversão e reciclagem configurável.
• Cofre de Fotos Privadas: Proteja fotos e documentos com o Android Photo Picker sem permissões de armazenamento, encriptados localmente em AES-256-GCM (.nomedia).
• Proteção Ativa e Disfarces: Bloqueio progressivo contra força bruta, proteção contra capturas de ecrã (FLAG_SECURE), Calculadora funcional, erro falso, agitar para bloquear e PIN de coação (Duress).
• Captura de Intrusos e Auditoria SHA-256: Regista tentativas falhadas localmente, verifica integridade SHA-256 e exporta CSV.
• Preenchimento Automático, CSV e Cópias .plk: Autofill offline autenticado, importação CSV (Chrome, Bitwarden, 1Password), exportação CSV/JSON com PIN, cópias .plk com verificador, widget e Android TV.

🛡️ PRIVACIDADE 100% LOCAL:
Sem anúncios, sem telemetria nem rastreamento e sem contas na nuvem. O seu cofre encriptado e registos nunca saem do dispositivo.

────────────────────────────────────────
USO E DIVULGAÇÃO DA API ACCESSIBILITYSERVICE
────────────────────────────────────────
O PureLock utiliza a API AccessibilityService estritamente para fornecer a função principal de Bloqueio de Aplicações (App Shield).

• Como é utilizado: O PureLock monitoriza eventos de mudança de janela (TYPE_WINDOW_STATE_CHANGED) apenas para detetar a abertura de uma aplicação protegida e apresentar de imediato o ecrã de bloqueio seguro (PIN, Padrão, Knock ou Biometria).
• Privacidade e Proteção: O PureLock NÃO lê, captura ou acede a conteúdo do ecrã, teclas premidas, palavras-passe ou mensagens pessoais (canRetrieveWindowContent desativado).
• Zero Recolha de Dados: O PureLock não recolhe, carrega nem transmite os seus dados do cofre, utilização de apps ou credenciais.

Esta permissão é opcional, solicitada apenas ao ativar o App Shield, podendo ser gerida a qualquer momento nas Definições de Acessibilidade."""
    },
    {
        "locale": "fr-FR",
        "language": "French (France)",
        "title": "PureLock: Verrou Apps Sans Pub",
        "short_desc": "Verrou d'apps hors ligne, coffre AES-256, 2FA & photos. Zéro pub, zéro cloud.",
        "full_desc": """PureLock est une suite de confidentialité sans publicité, un verrou d'applications et un coffre-fort chiffré hors ligne conçu pour protéger vos apps, mots de passe, codes 2FA, photos privées et notes avec SQLCipher AES-256 et Android Keystore.

🔒 FONCTIONNALITÉS CLÉS :
• Bouclier d'Apps (App Shield) & Plages Horaires : Verrouillez toute application par PIN, Schéma 3×3 (tracé invisible), Code Knock à 4 quadrants ou Biométrie, avec plages horaires par app, clavier aléatoire et délai de grâce.
• Coffre Chiffré, 2FA & Historique : Stockez mots de passe, notes, cartes et codes 2FA TOTP en direct (avec QR otpauth:// hors ligne) dans SQLCipher AES-256 et Android Keystore AES-256-GCM. Inclut analyse d'entropie, historique des mots de passe avec restauration en 1 geste et corbeille auto-nettoyante.
• Coffre Photos Privées : Protégez vos photos via Android Photo Picker sans autorisation de stockage, chiffrées localement en AES-256-GCM (.nomedia).
• Défense Active & Leurres : Délais progressifs anti-force brute, blocage des captures d'écran (FLAG_SECURE), Calculatrice fonctionnelle, faux plantage, secouer pour verrouiller et PIN de contrainte (Duress).
• Capture d'Intrus & Audit SHA-256 : Enregistre les échecs localement, vérifie l'intégrité SHA-256 et exporte en CSV.
• Saisie Automatique, CSV & Sauvegardes .plk : Autofill hors ligne authentifié, import CSV (Chrome, Bitwarden, 1Password), export CSV/JSON protégé par PIN, sauvegardes .plk AES-256-GCM avec vérificateur, widget et Android TV.

🛡️ CONFIDENTIALITÉ 100% LOCALE :
Zéro publicité, zéro télémétrie ni traqueur, zéro identifiant publicitaire et zéro compte cloud. Votre coffre et vos journaux ne quittent jamais votre appareil.

────────────────────────────────────────
UTILISATION DE L'API ACCESSIBILITYSERVICE ET DIVULGATION
────────────────────────────────────────
PureLock utilise l'API AccessibilityService uniquement pour fournir sa fonctionnalité principale de verrouillage d'applications (App Shield).

• Utilisation : PureLock surveille les changements d'état des fenêtres (TYPE_WINDOW_STATE_CHANGED) uniquement pour détecter l'ouverture d'une application protégée au premier plan et afficher instantanément l'écran de verrouillage sécurisé (PIN, Schéma, Knock ou Biométrie).
• Confidentialité : PureLock NE lit, NE capture et N'accède à aucun contenu d'écran, frappe de clavier, mot de passe ou message privé (canRetrieveWindowContent désactivé).
• Zéro collecte de données : PureLock ne collecte, ne téléverse ni ne transmet vos données de coffre, votre usage d'applications ou vos identifiants.

Cette autorisation est facultative, demandée uniquement pour App Shield, et modifiable à tout moment dans les Paramètres d'Accessibilité."""
    },
    {
        "locale": "de-DE",
        "language": "German (Germany)",
        "title": "PureLock: App-Sperre Werbefrei",
        "short_desc": "Offline App-Sperre, AES-256 Tresor, 2FA & Fotos. Keine Werbung, keine Cloud.",
        "full_desc": """PureLock ist eine werbefreie Datenschutz-Suite, App-Sperre und verschlüsselter Offline-Tresor für Apps, Passwörter, 2FA-Codes, private Fotos und Notizen — geschützt durch SQLCipher AES-256 und Android Keystore.

🔒 HAUPTFUNKTIONEN:
• App Shield (App-Sperre) & Zeitpläne: Sichern Sie Apps per PIN, 3×3-Muster (unsichtbarer Pfad), 4-Quadranten-Knock-Code oder Biometrie — mit App-Zeitplänen, Zufallstastatur und Kulanzzeit.
• Hardware-Verschlüsselter Tresor, 2FA & Verlauf: Speichern Sie Passwörter, Notizen, Karten und Live-2FA-TOTP-Codes (mit Offline-otpauth://-QR) in SQLCipher AES-256 und Android Keystore AES-256-GCM. Mit Entropie-Analyse, Passwortverlauf samt 1-Tipp-Wiederherstellung und Papierkorb.
• Privater Fototresor: Verbergen Sie sensible Fotos über den Android Photo Picker ohne Speicherberechtigung, lokal verschlüsselt mit AES-256-GCM (.nomedia).
• Aktiver Manipulationsschutz & Tarnung: Brute-Force-Sperrfristen, Screenshot-Schutz (FLAG_SECURE), funktionierender Taschenrechner, Absturz-Dialog, Schüttelsperre und Notfall-PIN (Duress).
• Eindringlings-Schutz & SHA-256-Audit: Lokale Protokollierung, SHA-256-Integritätsprüfung und CSV-Export.
• Autofill, CSV-Migration & .plk-Backups: Authentifiziertes Offline-Autofill, CSV-Import (Chrome, Bitwarden, 1Password), PIN-geschützter CSV/JSON-Export, .plk-Backups mit Prüf-Modus, Widget und Android TV.

🛡️ 100% LOKALER DATENSCHUTZ:
Keine Werbung, keine Telemetrie oder Tracker, keine Werbe-ID und kein Cloud-Konto. Ihr Tresor, Fotos und Protokolle verlassen niemals Ihr Gerät.

────────────────────────────────────────
BARRIEREFREIHEITSDIENST (ACCESSIBILITY API) OFFENLEGUNG
────────────────────────────────────────
PureLock verwendet die AccessibilityService-API ausschließlich zur Bereitstellung der App-Sperrfunktion (App Shield).

• Verwendung: PureLock überwacht Fensterstatusänderungen (TYPE_WINDOW_STATE_CHANGED), um zu erkennen, wenn eine geschützte App im Vordergrund geöffnet wird, und zeigt sofort den sicheren Sperrbildschirm (PIN, Muster, Knock-Code oder Biometrie) an.
• Datenschutz: PureLock liest, erfasst oder speichert KEINE Bildschirminhalte, Tastatureingaben, Passwörter oder persönlichen Nachrichten (canRetrieveWindowContent deaktiviert).
• Keine Datenerfassung: PureLock sammelt, überträgt oder teilt keinerlei Tresordaten, App-Nutzung oder Zugangsdaten.

Die Berechtigung ist optional, wird nur für App Shield angefordert und kann jederzeit in den Bedienungshilfen-Einstellungen geändert werden."""
    },
    {
        "locale": "it-IT",
        "language": "Italian (Italy)",
        "title": "PureLock: Blocco App, No Ads",
        "short_desc": "Blocco app offline, vault AES-256, 2FA e foto. Zero pubblicità o cloud.",
        "full_desc": """PureLock è una suite di sicurezza senza pubblicità, blocco app e cassaforte crittografata offline per proteggere app, password, codici 2FA, foto private e note con SQLCipher AES-256 e Android Keystore.

🔒 FUNZIONALITÀ PRINCIPALI:
• App Shield (Blocco App) e Orari: Proteggi le app con PIN, Sequenza 3×3 (traccia invisibile), Codice Knock a 4 quadranti o Biometria, con orari personalizzati, tastierino casuale e periodo di grazia.
• Cassaforte Crittografata, 2FA e Cronologia: Salva password, note, carte e codici 2FA TOTP live (con QR otpauth:// offline) in SQLCipher AES-256 e Android Keystore AES-256-GCM. Con analisi entropia, cronologia password con ripristino rapido e cestino configurabile.
• Cassaforte Foto Private: Nascondi foto e documenti tramite Android Photo Picker senza permessi di archiviazione, cifrati in locale con AES-256-GCM (.nomedia).
• Difesa Attiva e Camuffamento: Blocco progressivo anti-forza bruta, blocco screenshot (FLAG_SECURE), Calcolatrice funzionante, finto arresto anomalo, scuoti per bloccare e PIN di coercizione (Duress).
• Cattura Intrusi e Audit SHA-256: Registra tentativi falliti in locale, esegue verifiche SHA-256 ed esporta in CSV.
• Autofill, CSV e Backup .plk: Compilazione automatica offline autenticata, importazione CSV (Chrome, Bitwarden, 1Password), export CSV/JSON con PIN, backup .plk con verifica integrità, widget e Android TV.

🛡️ PRIVACY 100% LOCALE:
Zero pubblicità, zero telemetria o tracciamento, nessun ID pubblicitario e nessun account cloud. Cassaforte e registri restano solo sul tuo dispositivo.

────────────────────────────────────────
USO E DIVULGAZIONE DELL'API ACCESSIBILITYSERVICE
────────────────────────────────────────
PureLock utilizza l'API AccessibilityService esclusivamente per fornire la sua funzione principale di Blocco App (App Shield).

• Utilizzo: PureLock monitora gli eventi di cambio stato della finestra (TYPE_WINDOW_STATE_CHANGED) unicamente per rilevare quando un'app protetta viene aperta in primo piano e mostrare immediatamente la schermata di blocco sicura (PIN, Sequenza, Knock o Biometria).
• Privacy e Protezione Dati: PureLock NON legge, cattura o accede ai contenuti dello schermo, tasti digitati, password o messaggi personali (canRetrieveWindowContent disattivato).
• Zero Raccolta Dati: PureLock non raccoglie, carica né trasmette dati della cassaforte, utilizzo delle app o credenziali.

L'autorizzazione è facoltativa, richiesta solo attivando App Shield, e può essere attivata o disattivata in qualsiasi momento nelle Impostazioni di Accessibilità."""
    },
    {
        "locale": "ru-RU",
        "language": "Russian (Russia)",
        "title": "PureLock: Сейф, Без рекламы",
        "short_desc": "Офлайн-блок приложений, сейф AES-256, 2FA и фото. Без рекламы и облака.",
        "full_desc": """PureLock — автономный комплекс безопасности без рекламы, блокировщик приложений и зашифрованный сейф для защиты приложений, паролей, кодов 2FA, личных фото и заметок на базе SQLCipher AES-256 и Android Keystore.

🔒 ОСНОВНЫЕ ВОЗМОЖНОСТИ:
• Защита приложений (App Shield) и расписание: Блокировка приложений по PIN, графическому ключу 3×3 (невидимый след), Knock-коду или биометрии, с расписаниями, случайной клавиатурой и отсрочкой.
• Шифрованный сейф, 2FA и история паролей: Хранение паролей, заметок, карт и живых 2FA TOTP (с офлайн-QR otpauth://) в SQLCipher AES-256 и Android Keystore AES-256-GCM. Анализ стойкости, история изменений с откатом в 1 касание и настраиваемая корзина.
• Скрытый фотосейф: Импорт фото через Android Photo Picker без разрешений на память с локальным шифрованием AES-256-GCM (.nomedia).
• Активная защита и маскировка: Прогрессивная задержка от перебора, запрет скриншотов (FLAG_SECURE), рабочий Калькулятор, ложный сбой, блокировка встряхиванием и тревожный PIN (Duress).
• Фиксация взломщиков и аудит SHA-256: Локальный журнал попыток, проверка целостности SHA-256 и экспорт CSV.
• Автозаполнение, CSV и бэкапы .plk: Офлайн-Autofill с мастер-замком, импорт CSV (Chrome, Bitwarden, 1Password), PIN-защищённый экспорт CSV/JSON, шифрованные копии .plk с проверкой, виджет и Android TV.

🛡️ 100% ЛОКАЛЬНАЯ КОНФИДЕНЦИАЛЬНОСТЬ:
Без рекламы, телеметрии, трекеров и облачных аккаунтов. Ваш сейф, фото и журналы никогда не покидают устройство.

────────────────────────────────────────
ИСПОЛЬЗОВАНИЕ API ACCESSIBILITYSERVICE
────────────────────────────────────────
PureLock использует AccessibilityService API исключительно для основной функции блокировки приложений (App Shield).

• Назначение: Отслеживаются только события смены окна (TYPE_WINDOW_STATE_CHANGED) для определения запуска защищенного приложения и мгновенного показа экрана блокировки (PIN, графический ключ, Knock-код или биометрия).
• Конфиденциальность: PureLock НЕ читает, НЕ собирает и НЕ перехватывает содержимое экрана, нажатия клавиш, пароли или личные сообщения (canRetrieveWindowContent отключён).
• Ноль сбора данных: PureLock не собирает и не передаёт данные сейфа, статистику приложений или учётные данные.

Разрешение необязательно, запрашивается только для App Shield и может быть отключено в любой момент в настройках Специальных возможностей."""
    },
    {
        "locale": "ja-JP",
        "language": "Japanese (Japan)",
        "title": "PureLock: アプリロック・広告なし",
        "short_desc": "オフラインのアプリロック＆AES-256保管庫・2FA・写真保護。広告・クラウドなし。",
        "full_desc": """PureLockは、SQLCipher AES-256とAndroid Keystoreのハードウェア暗号化でアプリ・パスワード・2FA・非公開写真・メモを端末内で保護する、広告なし・完全オフラインのプライバシー保管庫＆アプリロックです。

🔒 主な機能:
• アプリロック（App Shield）＆スケジュール: PIN、3×3パターン（軌跡非表示）、4分割ノックコード、生体認証で保護。曜日・時間帯指定、ランダムキーパッド、再ロック猶予時間に対応。
• 暗号化保管庫・2FA・パスワード履歴: パスワード、メモ、カード、ライブ2FA TOTP（オフラインotpauth:// QR対応）をSQLCipher AES-256で保護。強度・重複診断、ワンタップ復元付きパスワード履歴、ゴミ箱自動削除を搭載。
• 非公開写真保管庫: ストレージ権限不要のAndroid Photo Pickerから写真を取り込み、端末内でAES-256-GCM暗号化（.nomedia非表示）しピンチズームで閲覧可能。
• 不正対策＆カモフラージュ: 段階的ロック待機、画面キャプチャ防止（FLAG_SECURE）、電卓偽装、偽クラッシュ画面、シェイクロック、緊急デュレスPIN。
• 侵入者記録＆SHA-256監査: 解除失敗の記録、SHA-256整合性チェック、監査ログCSV出力。
• ローカル自動入力・CSV移行・.plkバックアップ: 認証付き自動入力、CSVインポート（Chrome/Bitwarden/1Password）、PIN保護CSV/JSON出力、復元前検証付き暗号化.plkバックアップ、ウィジェット、Android TV対応。

🛡️ 100%ローカルプライバシー保証:
広告、分析・テレメトリSDK、広告ID、クラウドアカウントは一切ありません。データは端末外へ送信されません。

────────────────────────────────────────
ユーザー補助（ACCESSIBILITY SERVICE）APIの利用開示
────────────────────────────────────────
PureLockは、コア機能である「アプリロック（App Shield）」を提供するためにのみAccessibilityService APIを使用します。

・使用目的: 保護対象アプリがフォアグラウンドで起動されたことを検知（TYPE_WINDOW_STATE_CHANGED）し、直ちに安全なロック画面（PIN・パターン・ノックコード・生体認証）を表示します。
・プライバシー保護: 画面上のテキスト、キー入力、パスワード、個人メッセージの閲覧・取得は一切行いません（canRetrieveWindowContentは無効）。
・データ収集ゼロ: 保管庫データ、アプリ利用履歴、認証情報を収集・アップロード・送信することはありません。

ユーザー補助権限は任意で、App Shield使用時のみリクエストされ、端末のユーザー補助設定からいつでも変更できます。"""
    },
    {
        "locale": "ko-KR",
        "language": "Korean (South Korea)",
        "title": "PureLock: 앱 잠금·금고, 광고 없음",
        "short_desc": "오프라인 앱 잠금, AES-256 금고, 2FA 및 비밀 사진함. 광고·클라우드 없음.",
        "full_desc": """PureLock은 SQLCipher AES-256 및 Android Keystore로 앱, 비밀번호, 2FA 코드, 비밀 사진, 메모를 기기 내부에서만 보호하는 광고 없는 오프라인 앱 잠금 및 암호화 금고입니다.

🔒 주요 기능:
• 앱 잠금(App Shield) 및 일정: PIN, 3×3 패턴(경로 숨김), 4분할 노크 코드, 생체 인증으로 모든 앱 보호. 앱별 시간·요일 일정, 랜덤 키패드, 재잠금 유예 시간 지원.
• 암호화 금고, 2FA 및 비밀번호 기록: 비밀번호, 메모, 카드, 실시간 2FA TOTP(오프라인 otpauth:// QR 포함)를 SQLCipher AES-256에 저장. 엔트로피·재사용 진단, 원탭 복원 비밀번호 기록, 휴지통 자동 삭제 지원.
• 암호화 비밀 사진 금고: 저장소 권한 없이 Android Photo Picker로 사진을 가져와 AES-256-GCM(.nomedia)으로 로컬 암호화 보관.
• 능동 방어 및 위장 화면: 무차별 대입 방지 단계별 대기, 화면 캡처 차단(FLAG_SECURE), 계산기 위장, 가짜 오류, 흔들어 잠금, 비상 Duress PIN.
• 침입자 기록 및 SHA-256 감사: 실패 시도 로컬 기록, SHA-256 무결성 검증 및 CSV 감사 로그 내보내기.
• 로컬 자동 완성, CSV 이전 및 .plk 백업: 마스터 잠금 오프라인 자동 완성, CSV 가져오기(Chrome·Bitwarden·1Password), PIN 보호 CSV/JSON 내보내기, 검증 가능한 .plk 백업, 위젯 및 Android TV 지원.

🛡️ 100% 로컬 개인정보 보호:
광고, 분석·텔레메트리 SDK, 광고 ID, 클라우드 계정 없이 모든 데이터가 기기 내부에만 안전하게 유지됩니다.

────────────────────────────────────────
접근성(ACCESSIBILITY SERVICE) API 사용 및 고지
────────────────────────────────────────
PureLock은 핵심 기능인 '앱 잠금(App Shield)' 제공을 위해서만 AccessibilityService API를 사용합니다.

• 사용 목적: 보호 앱의 포그라운드 실행을 감지(TYPE_WINDOW_STATE_CHANGED)하여 즉시 보안 잠금 화면(PIN, 패턴, 노크 코드, 생체 인증)을 표시합니다.
• 개인정보 보호: 화면 내용, 키 입력, 비밀번호 또는 개인 메시지를 절대 읽거나 수집·접근하지 않습니다(canRetrieveWindowContent 비활성화).
• 데이터 수집 제로: 금고 데이터, 앱 사용 기록, 인증 정보를 수집·업로드·전송하지 않습니다.

접근성 권한은 선택 사항이며 App Shield 사용 시에만 요청되고 기기의 접근성 설정에서 언제든 변경할 수 있습니다."""
    },
    {
        "locale": "zh-CN",
        "language": "Chinese (Simplified)",
        "title": "PureLock: 应用锁与保险箱 无广告",
        "short_desc": "离线应用锁、AES-256 保险箱、2FA 与私密相册。无广告、无遥测、无云端。",
        "full_desc": """PureLock 是一款无广告、无遥测的离线应用锁与加密隐私保险箱，依托 SQLCipher AES-256 与 Android Keystore 硬件密钥，在设备本地保护您的应用、密码、2FA 验证码、私密照片与笔记。

🔒 核心功能：
• 应用锁（App Shield）与定时规则：支持 PIN 码、九宫格图案（隐藏轨迹）、四象限敲击密码与生物识别，支持按应用设置时段与星期锁定、随机数字键盘与宽限期。
• 硬件加密保险箱、2FA 与密码历史：使用 SQLCipher AES-256 与 Android Keystore AES-256-GCM 保护密码、卡片、笔记和实时 2FA TOTP（含离线 otpauth:// 二维码）。支持密码强度诊断、历史版本一键回滚及回收站自动清理。
• 私密照片保险箱：通过无需存储权限的 Android Photo Picker 导入照片，本机 AES-256-GCM 加密与 .nomedia 隐藏。
• 主动防篡改与伪装模式：渐进冷却锁定、防截屏与后台遮罩（FLAG_SECURE）、计算器伪装、假崩溃弹窗、摇一摇锁屏与紧急胁迫 PIN。
• 入侵记录与 SHA-256 审计：本地记录失败尝试、SHA-256 完整性校验及安全日志 CSV 导出。
• 本地自动填充、CSV 迁移与 .plk 备份：受主锁保护的离线自动填充、Chrome/Bitwarden/1Password CSV 导入、PIN 验证 CSV/JSON 导出、支持校验的 .plk 加密备份、桌面小组件与 Android TV 支持。

🛡️ 100% 本地隐私保障：
零广告、零分析与遥测 SDK、无广告 ID、无云端账号。您的保险箱、照片与日志始终仅存于本机。

────────────────────────────────────────
无障碍服务（ACCESSIBILITY SERVICE）API 使用声明
────────────────────────────────────────
PureLock 仅使用 AccessibilityService API 提供核心“应用锁（App Shield）”功能。

• 使用方式：仅实时监听窗口状态变更事件（TYPE_WINDOW_STATE_CHANGED），用于检测受保护应用进入前台并立即显示安全锁屏（PIN、图案、敲击密码或生物识别）。
• 隐私保护：绝不读取、捕获或访问屏幕内容、按键输入、密码或个人消息（已禁用 canRetrieveWindowContent）。
• 零数据收集：不收集、上传或传输您的保险箱数据、应用使用记录或凭据。

无障碍权限为可选项，仅在启用 App Shield 时申请，您可随时在系统“无障碍设置”中开启或关闭。"""
    },
    {
        "locale": "zh-TW",
        "language": "Chinese (Traditional)",
        "title": "PureLock: 應用程式鎖與保險箱 無廣告",
        "short_desc": "離線應用程式鎖、AES-256 保險箱、2FA 與私密相簿。無廣告、無雲端。",
        "full_desc": """PureLock 是一款無廣告、無遙測追蹤的離線應用程式鎖與加密隱私保險箱，採用 SQLCipher AES-256 與 Android Keystore 硬體金鑰，在裝置本機保護您的應用程式、密碼、2FA 驗證碼、私密照片與筆記。

🔒 核心功能：
• 應用程式鎖（App Shield）與排程規則：支援 PIN 碼、3×3 圖形（隱藏軌跡）、四象限敲擊密碼與生物辨識，支援各應用程式自訂時段與星期排程、隨機數字鍵盤與寬限時間。
• 硬體加密保險箱、2FA 與密碼歷程：以 SQLCipher AES-256 與 Android Keystore AES-256-GCM 保護密碼、卡片、筆記與即時 2FA TOTP（含離線 otpauth:// QR 碼）。內建強度診斷、密碼歷程一鍵還原與垃圾桶自動清除。
• 私密照片保險箱：透過免儲存權限的 Android Photo Picker 匯入照片，本機 AES-256-GCM 加密並以 .nomedia 隱藏。
• 主動防護與偽裝模式：漸進式冷卻鎖定、防截圖保護（FLAG_SECURE）、計算機偽裝、假當機視窗、搖一搖鎖定與緊急脅迫 PIN 碼。
• 入侵紀錄與 SHA-256 稽核：本機記錄解鎖失敗、SHA-256 完整性驗證與安全日誌 CSV 匯出。
• 本機自動填入、CSV 移轉與 .plk 備份：受主鎖保護的離線自動填入、Chrome/Bitwarden/1Password CSV 匯入、PIN 驗證 CSV/JSON 匯出、支援預檢的 .plk 加密備份、小工具與 Android TV 支援。

🛡️ 100% 本機隱私保障：
零廣告、零分析與遙測 SDK、無廣告 ID、無雲端帳號。您的保險箱與紀錄絕不離開裝置。

────────────────────────────────────────
無障礙服務（ACCESSIBILITY SERVICE）API 使用聲明
────────────────────────────────────────
PureLock 僅使用 AccessibilityService API 提供核心「應用程式鎖（App Shield）」功能。

• 使用方式：僅即時監聽視窗狀態變更事件（TYPE_WINDOW_STATE_CHANGED），於受保護應用程式開啟時立即顯示安全鎖定畫面（PIN、圖形、敲擊密碼或生物辨識）。
• 隱私保護：絕不讀取、擷取或存取螢幕內容、按鍵輸入、密碼或私人訊息（已停用 canRetrieveWindowContent）。
• 零資料收集：不會收集、上傳或傳送您的保險箱資料、應用程式使用紀錄或憑證。

無障礙權限為選擇性項目，僅於啟用 App Shield 時請求，您可隨時於裝置的無障礙設定中變更。"""
    },
    {
        "locale": "vi",
        "language": "Vietnamese",
        "title": "PureLock: Khóa App Không Ads",
        "short_desc": "Khóa app offline, két AES-256, 2FA & ảnh riêng tư. Không quảng cáo, không cloud.",
        "full_desc": """PureLock là bộ công cụ bảo mật không quảng cáo, khóa ứng dụng và két mã hóa offline giúp bảo vệ ứng dụng, mật khẩu, mã 2FA, ảnh riêng tư và ghi chú ngay trên thiết bị với SQLCipher AES-256 và Android Keystore.

🔒 TÍNH NĂNG NỔI BẬT:
• Lá Chắn Ứng Dụng (App Shield) & Lịch Khóa: Khóa bất kỳ app nào bằng PIN, Hình vẽ 3×3 (ẩn nét), Knock Code 4 vùng hoặc Sinh trắc học; hỗ trợ lịch theo giờ/ngày, bàn phím xáo trộn và thời gian ân hạn.
• Két Mã Hóa Phần Cứng, 2FA & Lịch Sử Mật Khẩu: Lưu mật khẩu, ghi chú, thẻ và mã 2FA TOTP trực tiếp (kèm mã QR otpauth:// offline) trong SQLCipher AES-256 & Android Keystore AES-256-GCM. Có kiểm tra độ mạnh, lịch sử mật khẩu khôi phục 1 chạm và thùng rác tự dọn.
• Két Ảnh Riêng Tư: Ẩn ảnh và giấy tờ qua Android Photo Picker không cần quyền bộ nhớ, mã hóa AES-256-GCM (.nomedia).
• Phòng Vệ Chủ Động & Ngụy Trang: Khóa chờ chống dò mật khẩu, chống chụp màn hình (FLAG_SECURE), Máy tính hoạt động thật, Lỗi giả, Lắc để khóa và PIN khẩn cấp (Duress).
• Ghi Nhận Kẻ Xâm Nhập & Kiểm Toán SHA-256: Lưu lịch sử mở sai cục bộ, kiểm tra toàn vẹn SHA-256 và xuất CSV.
• Tự Điền Offline, Nhập/Xuất CSV & Sao Lưu .plk: Autofill có xác thực khóa chính, nhập CSV (Chrome, Bitwarden, 1Password), xuất CSV/JSON cần PIN, sao lưu .plk AES-256-GCM kèm bộ kiểm tra, Widget và Android TV.

🛡️ CAM KẾT RIÊNG TƯ 100% CỤC BỘ:
Không quảng cáo, không SDK theo dõi, không ID quảng cáo và không tài khoản đám mây. Dữ liệu luôn nằm trọn trên thiết bị của bạn.

────────────────────────────────────────
CÔNG KHAI SỬ DỤNG ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock sử dụng AccessibilityService API nghiêm ngặt chỉ nhằm phục vụ tính năng Khóa Ứng Dụng (App Shield).

• Mục đích sử dụng: PureLock chỉ theo dõi sự kiện thay đổi cửa sổ (TYPE_WINDOW_STATE_CHANGED) để nhận biết khi ứng dụng được bảo vệ mở lên và hiển thị ngay màn hình khóa an toàn (PIN, Hình vẽ, Knock Code hoặc Sinh trắc học).
• Bảo vệ quyền riêng tư: PureLock KHÔNG đọc, chụp hoặc truy cập nội dung màn hình, thao tác bàn phím, mật khẩu hoặc tin nhắn cá nhân (canRetrieveWindowContent đã tắt).
• Không thu thập dữ liệu: PureLock không thu thập, tải lên hoặc truyền dữ liệu két, lịch sử dùng ứng dụng hay thông tin đăng nhập của bạn.

Quyền Trợ năng là tùy chọn, chỉ yêu cầu khi bật App Shield và có thể bật/tắt bất cứ lúc nào trong Cài đặt Trợ năng."""
    },
    {
        "locale": "id",
        "language": "Indonesian",
        "title": "PureLock: Kunci Tanpa Iklan",
        "short_desc": "Kunci app offline, brankas AES-256, 2FA & foto pribadi. Tanpa iklan atau cloud.",
        "full_desc": """PureLock adalah aplikasi keamanan bebas iklan, pengunci aplikasi, dan brankas terenkripsi offline untuk melindungi aplikasi, kata sandi, kode 2FA, foto pribadi, dan catatan dengan SQLCipher AES-256 dan Android Keystore.

🔒 FITUR UTAMA:
• App Shield (Kunci Aplikasi) & Jadwal: Lindungi aplikasi dengan PIN, Pola 3×3 (jejak tak terlihat), Knock Code 4-Kuadran, atau Biometrik; lengkap dengan jadwal per aplikasi, keypad acak, dan masa tenggang.
• Brankas Enkripsi, 2FA & Riwayat Sandi: Simpan kata sandi, catatan, kartu, dan kode 2FA TOTP langsung (dengan QR otpauth:// offline) di SQLCipher AES-256 & Android Keystore AES-256-GCM. Tersedia audit entropi, riwayat sandi dengan pemulihan 1-ketuk, dan tempat sampah otomatis.
• Brankas Foto Pribadi: Sembunyikan foto lewat Android Photo Picker tanpa izin penyimpanan, terenkripsi lokal AES-256-GCM (.nomedia).
• Pertahanan Aktif & Penyamaran: Jeda brute-force progresif, blokir tangkapan layar (FLAG_SECURE), Kalkulator aktif, Crash Palsu, goyang untuk mengunci, dan PIN Darurat (Duress).
• Catatan Penyusup & Audit SHA-256: Merekam percobaan gagal secara lokal, verifikasi SHA-256, dan ekspor CSV.
• Autofill, Migrasi CSV & Cadangan .plk: Autofill offline terautentikasi, impor CSV (Chrome, Bitwarden, 1Password), ekspor CSV/JSON ber-PIN, cadangan .plk dengan pemverifikasi, Widget, dan Android TV.

🛡️ JAMINAN PRIVASI 100% LOKAL:
Tanpa iklan, tanpa SDK pelacakan, tanpa ID iklan, dan tanpa akun cloud. Brankas dan log tidak pernah meninggalkan perangkat Anda.

────────────────────────────────────────
PENGGUNAAN & PENGUNGKAPAN ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock menggunakan AccessibilityService API semata-mata untuk fitur utama Pengunci Aplikasi (App Shield).

• Cara Penggunaan: Memantau perubahan status jendela (TYPE_WINDOW_STATE_CHANGED) untuk mendeteksi pembukaan aplikasi terlindungi dan segera menampilkan layar kunci aman (PIN, Pola, Knock Code, atau Biometrik).
• Privasi Data: PureLock TIDAK membaca, merekam, atau mengakses konten layar, ketikan, kata sandi, atau pesan pribadi (canRetrieveWindowContent dinonaktifkan).
• Nol Pengumpulan Data: PureLock tidak mengumpulkan, mengunggah, atau mengirimkan data brankas, penggunaan aplikasi, maupun kredensial Anda.

Izin Aksesibilitas bersifat opsional, hanya diminta saat mengaktifkan App Shield, dan dapat diubah kapan saja di Pengaturan Aksesibilitas."""
    },
    {
        "locale": "hi-IN",
        "language": "Hindi",
        "title": "PureLock: ऐप लॉक, नो ऐड्स",
        "short_desc": "ऑफ़लाइन ऐप लॉक, AES-256 वॉल्ट, 2FA और फोटो लॉकर। बिना विज्ञापन या क्लाउड के।",
        "full_desc": """PureLock एक विज्ञापन-मुक्त, ट्रैकिंग-रहित ऑफ़लाइन ऐप लॉक और एन्क्रिप्टेड वॉल्ट है जो SQLCipher AES-256 और Android Keystore से आपके ऐप्स, पासवर्ड, 2FA कोड, निजी फ़ोटो और नोट्स की डिवाइस पर ही रक्षा करता है।

🔒 मुख्य विशेषताएँ:
• App Shield (ऐप लॉक) व शेड्यूल: PIN, 3×3 पैटर्न (अदृश्य रेखा), 4-क्वाड्रंट नॉक कोड या बायोमेट्रिक से ऐप लॉक करें; प्रति-ऐप समय शेड्यूल, रैंडम कीपैड और ग्रेस पीरियड सहित।
• एन्क्रिप्टेड वॉल्ट, 2FA व पासवर्ड इतिहास: SQLCipher AES-256 और Android Keystore AES-256-GCM में पासवर्ड, नोट्स, कार्ड और लाइव 2FA TOTP (ऑफ़लाइन otpauth:// QR सहित) सुरक्षित रखें। पासवर्ड ऑडिट, 1-टैप रोलबैक इतिहास और ऑटो-पर्ज ट्रैश शामिल हैं।
• निजी फ़ोटो वॉल्ट: बिना स्टोरेज अनुमति के Android Photo Picker से फ़ोटो छिपाएं, जो AES-256-GCM (.nomedia) से सुरक्षित रहते हैं।
• सक्रिय सुरक्षा व डिकॉय: ब्रूट-फ़ोर्स कूलडाउन, स्क्रीनशॉट ब्लॉक (FLAG_SECURE), कैलकुलेटर लॉक, नकली क्रैश, हिलाकर लॉक और ड्यूरेस PIN।
• घुसपैठिया रिकॉर्ड व SHA-256 ऑडिट: असफल प्रयासों का स्थानीय लॉग, SHA-256 जाँच और CSV एक्सपोर्ट।
• लोकल ऑटोफ़िल, CSV व .plk बैकअप: मास्टर-लॉक ऑफ़लाइन ऑटोफ़िल, CSV इम्पोर्ट (Chrome, Bitwarden, 1Password), PIN-सुरक्षित CSV/JSON एक्सपोर्ट, सत्यापन योग्य .plk बैकअप, विजेट और Android TV समर्थन।

🛡️ 100% स्थानीय गोपनीयता गारंटी:
कोई विज्ञापन नहीं, कोई ट्रैकिंग SDK नहीं, कोई विज्ञापन ID नहीं और कोई क्लाउड खाता नहीं। आपका डेटा केवल आपके डिवाइस पर रहता है।

────────────────────────────────────────
ACCESSIBILITY SERVICE API उपयोग और प्रकटीकरण
────────────────────────────────────────
PureLock केवल अपने मुख्य ऐप लॉक (App Shield) फीचर के लिए AccessibilityService API का उपयोग करता है।

• उद्देश्य: सुरक्षित ऐप खुलने का पता लगाने हेतु केवल विंडो परिवर्तन (TYPE_WINDOW_STATE_CHANGED) की निगरानी करता है और तुरंत सुरक्षित लॉक स्क्रीन (PIN, पैटर्न, नॉक कोड या बायोमेट्रिक) दिखाता है।
• गोपनीयता: PureLock स्क्रीन सामग्री, कीस्ट्रोक्स, पासवर्ड या निजी संदेशों को कभी नहीं पढ़ता या एक्सेस नहीं करता (canRetrieveWindowContent अक्षम है)।
• शून्य डेटा संग्रह: PureLock आपके वॉल्ट डेटा, ऐप उपयोग या क्रेडेंशियल्स को एकत्र, अपलोड या प्रसारित नहीं करता।

यह अनुमति वैकल्पिक है, केवल App Shield के लिए माँगी जाती है और डिवाइस की Accessibility Settings से कभी भी बदली जा सकती है।"""
    },
    {
        "locale": "tr-TR",
        "language": "Turkish (Turkey)",
        "title": "PureLock: Kilit, Reklamsız",
        "short_desc": "Çevrimdışı uygulama kilidi, AES-256 kasa, 2FA ve foto. Reklamsız, bulutsuz.",
        "full_desc": """PureLock, uygulamalarınızı, şifrelerinizi, 2FA kodlarınızı, gizli fotoğraflarınızı ve notlarınızı SQLCipher AES-256 ve Android Keystore ile cihazınızda koruyan reklamsız, telemetrisiz çevrimdışı uygulama kilidi ve şifreli kasadır.

🔒 TEMEL ÖZELLİKLER:
• App Shield (Uygulama Kilidi) ve Zamanlama: PIN, 3×3 Desen (görünmez iz), 4 Bölgeli Knock Kodu veya Biyometri ile koruma; uygulama bazlı saat/gün programları, rastgele tuş takımı ve gecikme süresi.
• Şifreli Kasa, 2FA ve Parola Geçmişi: Parola, not, kart ve canlı 2FA TOTP kodlarını (çevrimdışı otpauth:// QR ile) SQLCipher AES-256 ve Android Keystore AES-256-GCM ile saklayın. Entropi denetimi, tek dokunuşla geri yüklemeli parola geçmişi ve çöp kutusu içerir.
• Gizli Fotoğraf Kasası: Depolama izni olmadan Android Photo Picker ile gizli fotoğrafları AES-256-GCM (.nomedia) olarak saklayın.
• Aktif Koruma ve Kamuflaj: Kaba kuvvet bekleme kilidi, ekran görüntüsü engelleme (FLAG_SECURE), çalışan Hesap Makinesi, Sahte Çökme, sallayarak kilitleme ve Baskı PIN'i (Duress).
• İzinsiz Giriş Kaydı ve SHA-256 Denetimi: Başarısız denemeleri yerel kaydeder, SHA-256 doğrulaması ve CSV dışa aktarım sunar.
• Autofill, CSV Geçişi ve .plk Yedek: Kimlik doğrulamalı çevrimdışı Autofill, CSV içe aktarma (Chrome, Bitwarden, 1Password), PIN korumalı CSV/JSON dışa aktarım, doğrulanabilir .plk yedekleri, Widget ve Android TV desteği.

🛡️ %100 YEREL GİZLİLİK:
Reklam yok, takip SDK'sı yok, reklam kimliği yok ve bulut hesabı yok. Verileriniz asla cihazınızdan ayrılmaz.

────────────────────────────────────────
ACCESSIBILITY SERVICE API KULLANIMI VE AÇIKLAMASI
────────────────────────────────────────
PureLock, AccessibilityService API'sini yalnızca temel Uygulama Kilidi (App Shield) özelliği için kullanır.

• Kullanım: Korunan bir uygulamanın açıldığını algılamak ve güvenli kilit ekranını (PIN, Desen, Knock Kodu veya Biyometri) göstermek için yalnızca pencere durumu değişikliklerini (TYPE_WINDOW_STATE_CHANGED) izler.
• Gizlilik: Ekran içeriğini, tuş vuruşlarını, parolaları veya kişisel mesajları ASLA okumaz, kaydetmez veya erişmez (canRetrieveWindowContent devre dışıdır).
• Sıfır Veri Toplama: PureLock kasa verilerinizi, uygulama kullanımınızı veya kimlik bilgilerinizi toplamaz, yüklemez veya iletmez.

Bu izin isteğe bağlıdır, yalnızca App Shield için istenir ve cihazınızın Erişilebilirlik Ayarları'ndan dilediğiniz zaman kapatılabilir."""
    },
    {
        "locale": "th",
        "language": "Thai",
        "title": "PureLock: ล็อกแอป ไร้โฆษณา",
        "short_desc": "ล็อกแอปออฟไลน์ ตู้เซฟ AES-256, 2FA และซ่อนรูป ไร้โฆษณา ไร้คลาวด์",
        "full_desc": """PureLock คือชุดความปลอดภัยไร้โฆษณา ไร้การติดตาม แอปล็อก และตู้เซฟเข้ารหัสออฟไลน์ ปกป้องแอป รหัสผ่าน รหัส 2FA รูปภาพส่วนตัว และโน้ตด้วย SQLCipher AES-256 และ Android Keystore บนเครื่องของคุณ

🔒 ฟีเจอร์หลัก:
• ล็อกแอป (App Shield) และตารางเวลา: ป้องกันแอปด้วย PIN, รูปแบบ 3×3 (ซ่อนเส้น), รหัสเคาะ 4 ช่อง (Knock Code) หรือไบโอเมตริกซ์ ตั้งเวลาและวันแยกตามแอป พร้อมแป้นตัวเลขสุ่ม
• ตู้เซฟ 2FA และประวัติรหัสผ่าน: เก็บรหัสผ่าน โน้ต บัตร และ 2FA TOTP สด (พร้อม QR otpauth:// ออฟไลน์) ใน SQLCipher AES-256 และ Android Keystore AES-256-GCM พร้อมตรวจความแข็งแรง ประวัติรหัสผ่านย้อนกลับในแตะเดียว และถังขยะอัตโนมัติ
• ตู้เซฟรูปภาพส่วนตัว: ซ่อนรูปภาพผ่าน Android Photo Picker โดยไม่ต้องขอสิทธิ์พื้นที่เก็บข้อมูล เข้ารหัสในเครื่องด้วย AES-256-GCM (.nomedia)
• ป้องกันเชิงรุกและโหมดพรางตัว: หน่วงเวลาเมื่อใส่รหัสผิดซ้ำ ป้องกันแคปหน้าจอ (FLAG_SECURE) เครื่องคิดเลข แจ้งขัดข้องปลอม เขย่าเพื่อล็อก และ PIN ฉุกเฉิน
• บันทึกผู้บุกรุกและตรวจสอบ SHA-256: บันทึกการปลดล็อกผิดในเครื่อง ตรวจสอบ SHA-256 และส่งออก CSV
• ป้อนอัตโนมัติ CSV และสำรอง .plk: Autofill ออฟไลน์ นำเข้า CSV (Chrome, Bitwarden, 1Password) ส่งออก CSV/JSON ด้วย PIN ไฟล์สำรอง .plk พร้อมตัวตรวจสอบ วิดเจ็ต และ Android TV

🛡️ ความเป็นส่วนตัวในเครื่อง 100%:
ไม่มีโฆษณา ไม่มี SDK ติดตาม ไม่มีรหัสโฆษณา และไม่มีบัญชีคลาวด์ ข้อมูลทั้งหมดอยู่บนอุปกรณ์ของคุณเท่านั้น

────────────────────────────────────────
การเปิดเผยการใช้งาน ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock ใช้ AccessibilityService API เพื่อฟีเจอร์ล็อกแอป (App Shield) เท่านั้น

• วัตถุประสงค์: ตรวจจับการเปลี่ยนหน้าต่าง (TYPE_WINDOW_STATE_CHANGED) เพื่อรู้เมื่อแอปที่ปกป้องเปิดขึ้นและแสดงหน้าจอล็อกทันที (PIN, รูปแบบ, Knock Code หรือไบโอเมตริกซ์)
• ความเป็นส่วนตัว: ไม่อ่าน บันทึก หรือเข้าถึงเนื้อหาหน้าจอ การพิมพ์ รหัสผ่าน หรือข้อความส่วนตัวใดๆ (ปิดใช้งาน canRetrieveWindowContent)
• ไม่เก็บข้อมูลส่วนบุคคล: PureLock ไม่เก็บรวบรวม อัปโหลด หรือส่งข้อมูลตู้เซฟ การใช้งานแอป หรือรหัสผ่านของคุณ

สิทธิ์การเข้าถึงนี้เป็นทางเลือก ขอเฉพาะเมื่อเปิดใช้ App Shield และสามารถเปิด/ปิดได้ตลอดเวลาในการตั้งค่าการเข้าถึงของอุปกรณ์"""
    },
    {
        "locale": "ar",
        "language": "Arabic",
        "title": "PureLock: قفل وخزنة بلا إعلان",
        "short_desc": "قفل تطبيقات دون إنترنت، خزنة AES-256، 2FA وإخفاء صور. بلا إعلانات أو سحابة.",
        "full_desc": """PureLock هو تطبيق أمان وقفل تطبيقات وخزنة مشفرة تعمل دون إنترنت وبلا إعلانات لحماية تطبيقاتك وكلمات مرورك ورموز 2FA وصورك الخاصة باستخدام SQLCipher AES-256 و Android Keystore.

🔒 الميزات الرئيسية:
• درع التطبيقات (App Shield) والجدولة: اقفل أي تطبيق برمز PIN أو نمط 3×3 (بمسار مخفي) أو Knock Code أو البصمة، مع جداول أوقات وأيام ولوحة أرقام عشوائية.
• خزنة مشفرة و 2FA وسجل كلمات المرور: احفظ كلمات المرور والملاحظات والبطاقات ورموز 2FA TOTP الحية (مع رمز QR لـ otpauth:// دون إنترنت) في SQLCipher AES-256 و Android Keystore AES-256-GCM، مع تدقيق القوة واستعادة كلمات المرور السابقة بنقرة واحدة وسلة محذوفات قابلة للضبط.
• خزنة الصور الخاصة: أخفِ الصور الحساسة عبر Android Photo Picker دون أذونات تخزين، مشفرة محلياً بـ AES-256-GCM (.nomedia).
• دفاع نشط وتمويه: تهدئة تدريجية ضد التخمين، منع لقطات الشاشة (FLAG_SECURE)، آلة حاسبة حقيقية، تعطل وهمي، الهز للقفل ورمز PIN للإكراه (Duress).
• سجل الدخلاء وتدقيق SHA-256: تسجيل المحاولات الفاشلة محلياً مع فحص سلامة SHA-256 وتصدير CSV.
• ملء تلقائي، CSV ونسخ .plk: خدمة Autofill محلية، استيراد CSV (Chrome و Bitwarden و 1Password)، تصدير CSV/JSON برمز PIN، نسخ .plk مع أداة تحقق، ويدجت ودعم Android TV.

🛡️ خصوصية محلية 100%:
بلا إعلانات، بلا أدوات تتبع، بلا معرّف إعلاني وبلا حسابات سحابية. تبقى بياناتك حصراً داخل جهازك.

────────────────────────────────────────
إفصاح استخدام واجهة ACCESSIBILITY SERVICE API
────────────────────────────────────────
يستخدم PureLock واجهة AccessibilityService API حصرياً لتوفير ميزة قفل التطبيقات الرئيسية (App Shield).

• آلية الاستخدام: يراقب PureLock أحداث تغيير حالة النوافذ (TYPE_WINDOW_STATE_CHANGED) فقط لاكتشاف فتح تطبيق محمي وعرض شاشة القفل الآمنة فوراً (PIN أو النمط أو Knock Code أو البصمة).
• حماية الخصوصية: لا يقرأ PureLock أو يسجل أو يصل إلى محتوى الشاشة أو ضغطات المفاتيح أو كلمات المرور أو الرسائل الشخصية (تم تعطيل canRetrieveWindowContent).
• عدم جمع البيانات: لا يجمع PureLock أو يرفع أو ينقل بيانات خزنتك أو استخدام التطبيقات أو بيانات اعتمادك.

هذا الإذن اختياري ولا يُطلب إلا عند تفعيل App Shield، ويمكن تفعيله أو إيقافه في أي وقت من إعدادات إمكانية الوصول."""
    },
    {
        "locale": "nl-NL",
        "language": "Dutch (Netherlands)",
        "title": "PureLock: Slot, Geen Reclame",
        "short_desc": "Offline app-slot, AES-256 kluis, 2FA & fotokluis. Geen reclame, geen cloud.",
        "full_desc": """PureLock is een advertentie- en trackingvrije privacysuite, app-vergrendeling en offline versleutelde kluis voor apps, wachtwoorden, 2FA-codes, privéfoto's en notities met SQLCipher AES-256 en Android Keystore.

🔒 BELANGRIJKSTE FUNCTIES:
• App Shield & Aangepaste Schema's: Vergrendel elke app met PIN, 3×3-Patroon (onzichtbaar spoor), 4-kwadrant Knock Code of Biometrie, met tijdschema's per app, gehusseld toetsenbord en hervergrendel-pauze.
• Versleutelde Kluis, 2FA & Wachtwoordgeschiedenis: Bewaar wachtwoorden, notities, kaarten en live 2FA TOTP (met offline otpauth:// QR) in SQLCipher AES-256 en Android Keystore AES-256-GCM. Met entropie-audit, herstelbare wachtwoordgeschiedenis en instelbare prullenbak.
• Privé Fotokluis: Verberg gevoelige foto's via Android Photo Picker zonder opslagmachtigingen, lokaal versleuteld met AES-256-GCM (.nomedia).
• Actieve Beveiliging & Camouflage: Progressieve afkoeltijd tegen brute-force, blokkering van schermafbeeldingen (FLAG_SECURE), werkende Rekenmachine, nep-crash, schudden om te vergrendelen en nood-PIN.
• Indringersregistratie & SHA-256-audit: Lokale logs, SHA-256 integriteitscontrole en CSV-export.
• Autofill, CSV-migratie & .plk-Back-ups: Geauthenticeerde offline Autofill, CSV-import (Chrome, Bitwarden, 1Password), PIN-beveiligde CSV/JSON-export, .plk-back-ups met controlefunctie, Widget en Android TV.

🛡️ 100% LOKALE PRIVACY:
Geen advertenties, geen analytics of telemetrie, geen advertentie-ID en geen cloudaccounts. Je versleutelde kluis en logs verlaten nooit je apparaat.

────────────────────────────────────────
TOELICHTING ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock gebruikt de AccessibilityService API uitsluitend voor de kernfunctie App-vergrendeling (App Shield).

• Gebruik: PureLock controleert vensterstatuswijzigingen (TYPE_WINDOW_STATE_CHANGED) uitsluitend om te detecteren wanneer een beveiligde app wordt geopend en direct het vergrendelscherm (PIN, Patroon, Knock Code of Biometrie) te tonen.
• Privacy: PureLock leest, registreert of opent NOOIT scherminhoud, toetsaanslagen, wachtwoorden of persoonlijke berichten (canRetrieveWindowContent uitgeschakeld).
• Geen gegevensverzameling: PureLock verzamelt, uploadt of verzendt geen kluisgegevens, app-gebruik of inloggegevens.

Deze toestemming is optioneel, wordt alleen gevraagd voor App Shield en kan altijd worden gewijzigd in de Toegankelijkheidsinstellingen."""
    },
    {
        "locale": "pl-PL",
        "language": "Polish (Poland)",
        "title": "PureLock: Blokada, Bez Reklam",
        "short_desc": "Blokada aplikacji offline, sejf AES-256, 2FA i zdjęcia. Bez reklam i chmury.",
        "full_desc": """PureLock to wolny od reklam i telemetrii pakiet prywatności, blokada aplikacji oraz zaszyfrowany sejf offline chroniący aplikacje, hasła, kody 2FA, prywatne zdjęcia i notatki dzięki SQLCipher AES-256 i Android Keystore.

🔒 GŁÓWNE FUNKCJE:
• App Shield i Harmonogramy: Zabezpiecz aplikacje kodem PIN, Wzorem 3×3 (niewidoczna ścieżka), Kodem Knock lub Biometrią, z harmonogramami dla aplikacji, losową klawiaturą i karencją.
• Szyfrowany Sejf, 2FA i Historia Haseł: Przechowuj hasła, notatki, karty i kody 2FA TOTP na żywo (z kodem QR otpauth:// offline) w SQLCipher AES-256 i Android Keystore AES-256-GCM. Z audytem entropii, historią haseł z cofaniem zmian i konfigurowalnym koszem.
• Prywatny Sejf Zdjęć: Ukrywaj zdjęcia przez Android Photo Picker bez uprawnień do pamięci, szyfrowane lokalnie AES-256-GCM (.nomedia).
• Aktywna Obrona i Kamuflaż: Progresywne opóźnienie brute-force, blokada zrzutów ekranu (FLAG_SECURE), działający Kalkulator, fałszywy błąd, potrząśnij by zablokować i PIN przymusu.
• Rejestr Intruzów i Audyt SHA-256: Lokalne logi bezpieczeństwa, kontrola integralności SHA-256 i eksport CSV.
• Autouzupełnianie, CSV i Kopie .plk: Uwierzytelniony offline Autofill, import CSV (Chrome, Bitwarden, 1Password), eksport CSV/JSON na PIN, weryfikowalne kopie .plk, Widżet i Android TV.

🛡️ 100% LOKALNEJ PRYWATNOŚCI:
Zero reklam, zero telemetrii, brak ID reklamowego i brak kont w chmurze. Twój sejf i logi nigdy nie opuszczają urządzenia.

────────────────────────────────────────
UJAWNIENIE UŻYCIA ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock korzysta z AccessibilityService API wyłącznie w celu zapewnienia głównej funkcji Blokady Aplikacji (App Shield).

• Zastosowanie: Monitoruje zdarzenia zmiany okna (TYPE_WINDOW_STATE_CHANGED) wyłącznie w celu wykrycia uruchomienia chronionej aplikacji i natychmiastowego wyświetlenia ekranu blokady (PIN, Wzór, Knock Code lub Biometria).
• Prywatność: PureLock NIE odczytuje, NIE przechwytuje i NIE uzyskuje dostępu do zawartości ekranu, naciśnięć klawiszy, haseł ani prywatnych wiadomości (canRetrieveWindowContent wyłączone).
• Zero zbierania danych: PureLock nie gromadzi, nie przesyła ani nie udostępnia danych sejfu, historii aplikacji ani poświadczeń.

Uprawnienie jest opcjonalne, wymagane tylko dla App Shield i można je w dowolnym momencie zmienić w Ustawieniach Ułatwień Dostępu."""
    },
    {
        "locale": "uk",
        "language": "Ukrainian",
        "title": "PureLock: Замок, Без реклами",
        "short_desc": "Офлайн-блок додатків, сейф AES-256, 2FA і фото. Без реклами та хмари.",
        "full_desc": """PureLock — автономний захист приватності без реклами й телеметрії, блокувальник додатків і зашифрований сейф для додатків, паролів, кодів 2FA, приватних фото та нотаток із SQLCipher AES-256 та Android Keystore.

🔒 ОСНОВНІ МОЖЛИВОСТІ:
• App Shield і Розклади: Захист додатків PIN-кодом, графічним ключем 3×3 (невидимий слід), Knock-кодом або біометрією, з розкладами для кожного додатка, перемішаною клавіатурою та відтермінуванням.
• Шифрований сейф, 2FA та історія паролів: Паролі, нотатки, картки й живі 2FA TOTP (з офлайн-QR otpauth://) у SQLCipher AES-256 і Android Keystore AES-256-GCM. Аудит надійності, історія паролів із відкатом в 1 дотик та налаштовуваний кошик.
• Приватне фотосховище: Імпорт фото через Android Photo Picker без дозволів на пам'ять із локальним шифруванням AES-256-GCM (.nomedia).
• Активний захист і маскування: Пауза проти перебору, заборона скриншотів (FLAG_SECURE), робочий Калькулятор, фальшивий збій, струшування для блокування та тривожний PIN (Duress).
• Журнал зловмисників і аудит SHA-256: Локальний журнал безпеки, перевірка цілісності SHA-256 та експорт CSV.
• Автозаповнення, CSV і бекапи .plk: Локальний Autofill, імпорт CSV (Chrome, Bitwarden, 1Password), PIN-експорт CSV/JSON, шифровані копії .plk із перевіркою, віджет і Android TV.

🛡️ 100% ЛОКАЛЬНА ПРИВАТНІСТЬ:
Без реклами, телеметрії, трекерів і хмарних акаунтів. Ваш сейф, фото та журнали ніколи не покидають пристрій.

────────────────────────────────────────
РОЗКРИТТЯ ВИКОРИСТАННЯ ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock використовує AccessibilityService API виключно для основної функції блокування додатків (App Shield).

• Призначення: Відстежує лише події зміни вікна (TYPE_WINDOW_STATE_CHANGED) для виявлення запуску захищеного додатку та миттєвого показу екрана блокування (PIN, графічний ключ, Knock-код або біометрія).
• Приватність: PureLock НЕ читає, НЕ перехоплює та НЕ збирає вміст екрана, натискання клавіш, паролі чи особисті повідомлення (canRetrieveWindowContent вимкнено).
• Нуль збору даних: PureLock не збирає, не завантажує і не передає дані сейфа, використання додатків чи паролі.

Дозвіл є необов'язковим, запитується лише для App Shield і може бути вимкнений у будь-який момент у налаштуваннях Спеціальних можливостей."""
    },
    {
        "locale": "sv-SE",
        "language": "Swedish (Sweden)",
        "title": "PureLock: Applås, Ingen Reklam",
        "short_desc": "Offline applås, AES-256 valv, 2FA & fotovalv. Ingen reklam, inget moln.",
        "full_desc": """PureLock är en reklam- och spårningsfri integritetssvit, applås och offline krypterat valv för appar, lösenord, 2FA-koder, privata foton och anteckningar med SQLCipher AES-256 och Android Keystore.

🔒 HUVUDFUNKTIONER:
• App Shield (Applås) & Scheman: Lås appar med PIN, 3×3-Mönster (osynligt spår), 4-kvadrant Knock-kod eller Biometri, med anpassade tidsscheman, blandad knappsats och nådatid.
• Krypterat Valv, 2FA & Lösenordshistorik: Lagra lösenord, anteckningar, kort och live 2FA TOTP (med offline otpauth:// QR) i SQLCipher AES-256 och Android Keystore AES-256-GCM. Med entropikontroll, lösenordshistorik med återställning och papperskorg.
• Privat Fotovalv: Dölj foton via Android Photo Picker utan lagringsbehörigheter, lokalt krypterade med AES-256-GCM (.nomedia).
• Aktivt Skydd & Kamouflage: Progressiv brute-force-fördröjning, skärmdumpsblockering (FLAG_SECURE), fungerande Miniräknare, falsk krasch, skaka för låsning och nöd-PIN.
• Inkräktarlogg & SHA-256-granskning: Lokala loggar, SHA-256 integritetskontroll och CSV-export.
• Autofyll, CSV-migrering & .plk-Backuper: Autentiserad offline-autofyll, CSV-import (Chrome, Bitwarden, 1Password), PIN-skyddad CSV/JSON-export, verifierbara .plk-backuper, Widget och Android TV.

🛡️ 100% LOKAL INTEGRITET:
Ingen reklam, ingen telemetri, inget annons-ID och inga molnkonton. Ditt krypterade valv och dina loggar lämnar aldrig enheten.

────────────────────────────────────────
ANVÄNDNING AV ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock använder AccessibilityService API enbart för kärnfunktionen Applås (App Shield).

• Användning: Övervakar fönsterändringar (TYPE_WINDOW_STATE_CHANGED) enbart för att upptäcka när en skyddad app öppnas och direkt visa låsskärmen (PIN, Mönster, Knock-kod eller Biometri).
• Integritet: PureLock läser, sparar eller överför ALDRIG skärminnehåll, tangenttryckningar, lösenord eller privata meddelanden (canRetrieveWindowContent inaktiverat).
• Ingen datainsamling: PureLock samlar inte in, laddar upp eller skickar dina valvdata, appanvändning eller inloggningsuppgifter.

Behörigheten är valfri, begärs endast för App Shield och kan ändras när som helst i enhetens Tillgänglighetsinställningar."""
    },
    {
        "locale": "da-DK",
        "language": "Danish (Denmark)",
        "title": "PureLock: Applås, Uden Reklame",
        "short_desc": "Offline applås, AES-256 boks, 2FA & fotoboks. Ingen reklamer, ingen sky.",
        "full_desc": """PureLock er en reklame- og sporingsfri privatlivssuite, applås og offline krypteret boks til apps, adgangskoder, 2FA-koder, private fotos og noter med SQLCipher AES-256 og Android Keystore.

🔒 NØGLEFUNKTIONER:
• App Shield (Applås) & Tidsplaner: Lås apps med PIN, 3×3-Mønster (usynligt spor), 4-kvadrant Knock-kode eller Biometri, med tidsplaner pr. app, blandet tastatur og henstandstid.
• Krypteret Boks, 2FA & Kodehistorik: Gem adgangskoder, noter, kort og live 2FA TOTP (med offline otpauth:// QR) i SQLCipher AES-256 og Android Keystore AES-256-GCM. Med entropianalyse, kodehistorik med 1-tryks gendannelse og papirkurv.
• Privat Fotoboks: Skjul fotos via Android Photo Picker uden lagertilladelser, krypteret lokalt med AES-256-GCM (.nomedia).
• Aktiv Beskyttelse & Camouflage: Progressiv brute-force-spærring, skærmbilledeblokering (FLAG_SECURE), fungerende Lommeregner, falsk nedbrud, ryst for at låse og nød-PIN.
• Ubuden Gæst-log & SHA-256-revision: Lokale sikkerhedslogs, SHA-256 integritetstjek og CSV-eksport.
• Autofyld, CSV-import & .plk-Backups: Godkendt offline Autofyld, CSV-import (Chrome, Bitwarden, 1Password), PIN-sikret CSV/JSON-eksport, verificerbare .plk-backups, Widget og Android TV.

🛡️ 100% LOKALT PRIVATLIV:
Ingen reklamer, ingen telemetri, intet annonce-ID og ingen skykonti. Din krypterede boks og logs forlader aldrig din enhed.

────────────────────────────────────────
OPLYSNING OM ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock bruger udelukkende AccessibilityService API til kernefunktionen Applås (App Shield).

• Brug: Overvåger vinduesændringer (TYPE_WINDOW_STATE_CHANGED) udelukkende for at opdage, når en beskyttet app åbnes, og straks vise låseskærmen (PIN, Mønster, Knock-kode eller Biometri).
• Privatliv: PureLock læser, gemmer eller tilgår ALDRIG skærmindhold, tastetryk, adgangskoder eller private beskeder (canRetrieveWindowContent deaktiveret).
• Ingen dataindsamling: PureLock indsamler, uploader eller sender ikke dine boksdata, appbrug eller adgangskoder.

Tilladelsen er valgfri, anmodes kun for App Shield og kan når som helst ændres i enhedens Tilgængelighedsindstillinger."""
    },
    {
        "locale": "fi-FI",
        "language": "Finnish (Finland)",
        "title": "PureLock: Lukko, Ei Mainoksia",
        "short_desc": "Offline-sovelluslukko, AES-256 holvi, 2FA & kuvat. Ei mainoksia tai pilveä.",
        "full_desc": """PureLock on mainokseton offline-tietosuojapaketti, sovelluslukko ja salattu holvi sovelluksille, salasanoille, 2FA-koodeille, yksityisille kuville ja muistiinpanoille SQLCipher AES-256:lla ja Android Keystorella.

🔒 PÄÄOMINAISUUDET:
• App Shield (Sovelluslukko) & Aikataulut: Suojaa sovellukset PIN-koodilla, 3×3-kuviolla (näkymätön viiva), Knock-koodilla tai biometriikalla; sovelluskohtaiset aikataulut, sekoitettu näppäimistö ja viiveaika.
• Salattu Holvi, 2FA & Salasanahistoria: Tallenna salasanat, muistiinpanot, kortit ja live 2FA TOTP (offline otpauth:// QR) SQLCipher AES-256 -kantaan ja Android Keystore AES-256-GCM:llä. Entropia-analyysi, salasanahistoria palautuksella ja roskakori.
• Yksityinen Kuvaholvi: Piilota kuvat Android Photo Pickerillä ilman tallennuslupia, salattuna paikallisesti AES-256-GCM:llä (.nomedia).
• Aktiivinen Suojaus & Naamiointi: Asteittainen brute-force-viive, kuvakaappausesto (FLAG_SECURE), toimiva Laskin, valekaatuminen, ravistuslukitus ja hätä-PIN.
• Tunkeilijaloki & SHA-256-tarkastus: Paikalliset lokit, SHA-256-eheystarkistus ja CSV-vienti.
• Automaattitäyttö, CSV & .plk-Varmuuskopiot: Paikallinen Autofill, CSV-tuonti (Chrome, Bitwarden, 1Password), PIN-suojattu CSV/JSON-vienti, tarkistettavat .plk-varmuuskopiot, Widget ja Android TV.

🛡️ 100% PAIKALLINEN TIETOSUOJA:
Ei mainoksia, ei telemetriaa, ei mainostunnusta eikä pilvitilejä. Salatut tietosi eivät koskaan poistu laitteeltasi.

────────────────────────────────────────
ACCESSIBILITY SERVICE API -TIEDONANTO
────────────────────────────────────────
PureLock käyttää AccessibilityService API -rajapintaa ainoastaan ydintoimintoonsa Sovelluslukkoon (App Shield).

• Käyttö: Seuraa ikkunan tilan muutoksia (TYPE_WINDOW_STATE_CHANGED) vain havaitakseen suojatun sovelluksen avaamisen ja näyttääkseen lukitusnäytön (PIN, Kuvio, Knock-koodi tai Biometriikka) heti.
• Tietosuoja: PureLock EI KOSKAAN lue, tallenna tai lähetä näytön sisältöä, näppäinpainalluksia, salasanoja tai yksityisviestejä (canRetrieveWindowContent pois käytöstä).
• Ei tiedonkeruuta: PureLock ei kerää, lataa tai välitä holvitietojasi, sovelluskäyttöäsi tai tunnuksiasi.

Lupa on valinnainen, sitä pyydetään vain App Shieldiä varten ja sen voi muuttaa milloin tahansa laitteen Esteettömyysasetuksissa."""
    },
    {
        "locale": "no-NO",
        "language": "Norwegian (Norway)",
        "title": "PureLock: Applås, Uten Reklame",
        "short_desc": "Offline applås, AES-256 hvelv, 2FA & bildehvelv. Ingen reklame, ingen sky.",
        "full_desc": """PureLock er en reklame- og sporingsfri personvernpakke, applås og offline kryptert hvelv for apper, passord, 2FA-koder, private bilder og notater med SQLCipher AES-256 og Android Keystore.

🔒 HOVEDFUNKSJONER:
• App Shield (Applås) & Tidsplaner: Lås apper med PIN, 3×3-Mønster (usynlig spor), Knock-kode eller Biometri, med egne tidsplaner, blandet tastatur og utsettelsestid.
• Kryptert Hvelv, 2FA & Passordhistorikk: Lagre passord, notater, kort og live 2FA TOTP (med offline otpauth:// QR) i SQLCipher AES-256 og Android Keystore AES-256-GCM. Med entropianalyse, passordhistorikk med tilbakerulling og papirkurv.
• Privat Bildehvelv: Skjul bilder via Android Photo Picker uten lagringstillatelser, kryptert lokalt med AES-256-GCM (.nomedia).
• Aktiv Beskyttelse & Kamuflasje: Progressiv brute-force-ventetid, skjermbildeblokkering (FLAG_SECURE), fungerende Kalkulator, falsk krasj, rist for å låse og nød-PIN.
• Inntrengerlogg & SHA-256-revisjon: Lokale sikkerhetslogger, SHA-256 integritetssjekk og CSV-eksport.
• Autofyll, CSV-import & .plk-Sikkerhetskopier: Autentisert lokal Autofyll, CSV-import (Chrome, Bitwarden, 1Password), PIN-beskyttet CSV/JSON-eksport, verifiserbare .plk-sikkerhetskopier, Widget og Android TV.

🛡️ 100% LOKALT PERSONVERN:
Ingen reklame, ingen telemetri, ingen annonse-ID og ingen skykontoer. Krypterte data forlater aldri enheten din.

────────────────────────────────────────
OPPLYSNING OM ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock bruker AccessibilityService API utelukkende til kjernefunksjonen Applås (App Shield).

• Bruk: Overvåker vindusendringer (TYPE_WINDOW_STATE_CHANGED) kun for å oppdage når en beskyttet app åpnes og vise låseskjermen (PIN, Mønster, Knock-kode eller Biometri) umiddelbart.
• Personvern: PureLock leser, lagrer eller sender ALDRI skjerminnhold, tastetrykk, passord eller private meldinger (canRetrieveWindowContent deaktivert).
• Ingen datainnsamling: PureLock samler ikke inn, laster opp eller overfører hvelvdata, appbruk eller påloggingsinformasjon.

Tillatelsen er valgfri, bes kun om for App Shield og kan når som helst endres i Tilgjengelighetsinnstillingene."""
    },
    {
        "locale": "cs-CZ",
        "language": "Czech (Czechia)",
        "title": "PureLock: Zámek, Bez Reklam",
        "short_desc": "Offline zámek aplikací, trezor AES-256, 2FA a fotky. Bez reklam a cloudu.",
        "full_desc": """PureLock je bezpečnostní sada bez reklam, zámek aplikací a offline šifrovaný trezor pro aplikace, hesla, 2FA kódy, soukromé fotky a poznámky chráněný pomocí SQLCipher AES-256 a Android Keystore.

🔒 HLAVNÍ FUNKCE:
• App Shield (Zámek aplikací) a Rozvrhy: Zamkněte aplikace pomocí PIN, Vzoru 3×3 (neviditelná stopa), Knock kódu nebo Biometrie, s časovými rozvrhy, zamíchanou klávesnicí a dobou odkladu.
• Šifrovaný trezor, 2FA a Historie hesel: Ukládejte hesla, poznámky, karty a živé 2FA TOTP (s offline QR otpauth://) v SQLCipher AES-256 a Android Keystore AES-256-GCM. S auditem entropie, historií hesel s vrácením změny a nastavitelným košem.
• Soukromý trezor fotek: Skryjte citlivé fotky přes Android Photo Picker bez oprávnění úložiště, lokálně šifrované AES-256-GCM (.nomedia).
• Aktivní ochrana a Kamufláž: Progresivní prodleva proti hrubé síle, blokování snímků obrazovky (FLAG_SECURE), funkční Kalkulačka, falešný pád, zatřesení pro zamknutí a tísňový PIN.
• Záznam narušitelů a SHA-256 audit: Lokální bezpečnostní protokoly, ověření SHA-256 a export CSV.
• Automatické vyplňování, CSV a Zálohy .plk: Lokální Autofill, import CSV (Chrome, Bitwarden, 1Password), PINem chráněný export CSV/JSON, ověřitelné zálohy .plk, Widget a Android TV.

🛡️ 100% LOKÁLNÍ SOUKROMÍ:
Žádné reklamy, žádná telemetrie, žádné reklamní ID ani cloudové účty. Váš trezor nikdy neopustí zařízení.

────────────────────────────────────────
PROHLÁŠENÍ K ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock používá AccessibilityService API výhradně pro hlavní funkci Zámek aplikací (App Shield).

• Použití: Sleduje události změny okna (TYPE_WINDOW_STATE_CHANGED) pouze za účelem zjištění otevření chráněné aplikace a okamžitého zobrazení zamykací obrazovky (PIN, Vzor, Knock kód nebo Biometrie).
• Soukromí: PureLock NIKDY nečte, neshromažďuje ani nepřenáší obsah obrazovky, stisky kláves, hesla ani osobní zprávy (canRetrieveWindowContent vypnuto).
• Žádný sběr dat: PureLock neshromažďuje, nenahrává ani neodesílá data trezoru, používání aplikací ani přihlašovací údaje.

Oprávnění je volitelné, vyžaduje se pouze pro App Shield a lze jej kdykoli změnit v Nastavení přístupnosti."""
    },
    {
        "locale": "hu-HU",
        "language": "Hungarian (Hungary)",
        "title": "PureLock: Appzár, Reklámmentes",
        "short_desc": "Offline alkalmazászár, AES-256 széf, 2FA és fotók. Reklám és felhő nélkül.",
        "full_desc": """A PureLock egy reklám- és követésmentes offline adatvédelmi csomag, alkalmazászár és titkosított széf appjai, jelszavai, 2FA kódjai, privát fotói és jegyzetei védelmére SQLCipher AES-256 és Android Keystore segítségével.

🔒 FŐBB FUNKCIÓK:
• App Shield (Alkalmazászár) és Ütemezés: Zároljon appokat PIN-kóddal, 3×3 Mintával (láthatatlan útvonal), Knock kóddal vagy Biometriával, alkalmazásonkénti időzítéssel és kevert billentyűzettel.
• Titkosított Széf, 2FA és Jelszóelőzmények: Tároljon jelszavakat, jegyzeteket, kártyákat és élő 2FA TOTP kódokat (offline otpauth:// QR-rel) SQLCipher AES-256 és Android Keystore AES-256-GCM védelemmel. Entrópia-elemzéssel, egyérintéses visszaállítású jelszóelőzményekkel és lomtárral.
• Privát Fotószéf: Rejtse el fotóit az Android Photo Pickerrel tárhelyengedély nélkül, helyi AES-256-GCM titkosítással (.nomedia).
• Aktív Védelem és Álcázás: Fokozatos brute-force késleltetés, képernyőkép-tiltás (FLAG_SECURE), működő Számológép, hamis összeomlás, rázásra zárolás és vész-PIN.
• Behatoló Napló és SHA-256 Audit: Helyi naplók, SHA-256 integritás-ellenőrzés és CSV export.
• Automatikus Kitöltés, CSV és .plk Mentés: Hitelesített helyi Autofill, CSV import (Chrome, Bitwarden, 1Password), PIN-védett CSV/JSON export, ellenőrizhető .plk mentések, Widget és Android TV.

🛡️ 100% HELYI ADATVÉDELEM:
Nincs reklám, nincs telemetria, nincs hirdetési azonosító és nincs felhőfiók. Adatai soha nem hagyják el az eszközt.

────────────────────────────────────────
ACCESSIBILITY SERVICE API NYILATKOZAT
────────────────────────────────────────
A PureLock kizárólag az Alkalmazászár (App Shield) fő funkcióhoz használja az AccessibilityService API-t.

• Használat: Kizárólag az ablakállapot-változásokat (TYPE_WINDOW_STATE_CHANGED) figyeli a védett appok megnyitásának észleléséhez és a zárolási képernyő (PIN, Minta, Knock kód vagy Biometria) azonnali megjelenítéséhez.
• Adatvédelem: A PureLock SOHA nem olvas, rögzít vagy továbbít képernyőtartalmat, billentyűleütéseket, jelszavakat vagy személyes üzeneteket (canRetrieveWindowContent letiltva).
• Nulla adatgyűjtés: A PureLock nem gyűjt, nem tölt fel és nem továbbít széfadatokat, alkalmazáshasználatot vagy hitelesítő adatokat.

Az engedély opcionális, csak az App Shield használatához szükséges, és bármikor módosítható a Kisegítő lehetőségek beállításaiban."""
    },
    {
        "locale": "ro",
        "language": "Romanian",
        "title": "PureLock: Blocare Fără Reclame",
        "short_desc": "Blocare aplicații offline, seif AES-256, 2FA & foto. Fără reclame sau cloud.",
        "full_desc": """PureLock este o suită de confidențialitate fără reclame, blocare aplicații și seif criptat offline pentru aplicații, parole, coduri 2FA, fotografii private și notițe cu SQLCipher AES-256 și Android Keystore.

🔒 FUNCȚII PRINCIPALE:
• App Shield (Blocare Aplicații) și Programe: Protejează aplicațiile cu PIN, Model 3×3 (traseu invizibil), Cod Knock sau Biometrie, cu intervale orare per aplicație, tastatură amestecată și perioadă de grație.
• Seif Criptat, 2FA și Istoric Parole: Salvează parole, notițe, carduri și coduri 2FA TOTP live (cu QR otpauth:// offline) în SQLCipher AES-256 și Android Keystore AES-256-GCM. Cu audit de entropie, istoric parole cu revenire rapidă și coș de gunoi configurabil.
• Seif Foto Privat: Ascunde fotografii prin Android Photo Picker fără permisiuni de stocare, criptate local AES-256-GCM (.nomedia).
• Protecție Activă și Camuflaj: Blocare progresivă anti-forță brută, blocarea capturilor de ecran (FLAG_SECURE), Calculator funcțional, eroare falsă, scutură pentru blocare și PIN de urgență.
• Jurnal Intruși și Audit SHA-256: Înregistrare locală, verificare SHA-256 și export CSV.
• Completare Automată, CSV și Backup .plk: Autofill offline autentificat, import CSV (Chrome, Bitwarden, 1Password), export CSV/JSON protejat prin PIN, backup-uri .plk verificabile, Widget și Android TV.

🛡️ CONFIDENȚIALITATE 100% LOCALĂ:
Fără reclame, fără telemetrie, fără ID publicitar și fără conturi în cloud. Datele tale nu părăsesc niciodată dispozitivul.

────────────────────────────────────────
UTILIZAREA ȘI DIVULGAREA ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock folosește AccessibilityService API strict pentru funcția principală de Blocare Aplicații (App Shield).

• Cum se utilizează: Monitorizează evenimentele de schimbare a ferestrei (TYPE_WINDOW_STATE_CHANGED) doar pentru a detecta deschiderea unei aplicații protejate și a afișa imediat ecranul de blocare (PIN, Model, Knock Code sau Biometrie).
• Confidențialitate: PureLock NU citește, NU colectează și NU accesează conținutul ecranului, tastele apăsate, parolele sau mesajele personale (canRetrieveWindowContent dezactivat).
• Zero colectare de date: PureLock nu colectează, nu încarcă și nu transmite datele seifului, utilizarea aplicațiilor sau credențialele tale.

Permisiunea este opțională, solicitată doar pentru App Shield, și poate fi modificată oricând din Setările de Accesibilitate."""
    },
    {
        "locale": "el-GR",
        "language": "Greek (Greece)",
        "title": "PureLock: Κλείδωμα Χωρίς Ads",
        "short_desc": "Offline κλείδωμα, θησαυροφυλάκιο AES-256, 2FA & φωτό. Χωρίς διαφημίσεις.",
        "full_desc": """Το PureLock είναι μια σουίτα απορρήτου χωρίς διαφημίσεις, κλείδωμα εφαρμογών και offline κρυπτογραφημένο θησαυροφυλάκιο για εφαρμογές, κωδικούς, 2FA, ιδιωτικές φωτογραφίες και σημειώσεις με SQLCipher AES-256 και Android Keystore.

🔒 ΚΥΡΙΑ ΧΑΡΑΚΤΗΡΙΣΤΙΚΑ:
• App Shield (Κλείδωμα Εφαρμογών) & Προγράμματα: Κλειδώστε εφαρμογές με PIN, Μοτίβο 3×3 (αόρατη διαδρομή), Knock Code ή Βιομετρικά, με ωράρια ανά εφαρμογή και ανακατεμένο πληκτρολόγιο.
• Κρυπτογραφημένο Θησαυροφυλάκιο, 2FA & Ιστορικό: Αποθηκεύστε κωδικούς, σημειώσεις, κάρτες και ζωντανό 2FA TOTP (με offline QR otpauth://) σε SQLCipher AES-256 και Android Keystore AES-256-GCM. Με έλεγχο εντροπίας, ιστορικό κωδικών με επαναφορά και ρυθμιζόμενο κάδο.
• Ιδιωτικό Θησαυροφυλάκιο Φωτογραφιών: Απόκρυψη φωτογραφιών μέσω Android Photo Picker χωρίς άδειες αποθήκευσης, με τοπική κρυπτογράφηση AES-256-GCM (.nomedia).
• Ενεργή Προστασία & Καμουφλάζ: Προοδευτική καθυστέρηση brute-force, αποκλεισμός στιγμιοτύπων (FLAG_SECURE), λειτουργική Αριθμομηχανή, ψεύτικο σφάλμα, κούνημα για κλείδωμα και PIN ανάγκης.
• Καταγραφή Εισβολέων & Έλεγχος SHA-256: Τοπικά αρχεία ασφαλείας, έλεγχος SHA-256 και εξαγωγή CSV.
• Αυτόματη Συμπλήρωση, CSV & Αντίγραφα .plk: Τοπικό Autofill, εισαγωγή CSV (Chrome, Bitwarden, 1Password), εξαγωγή CSV/JSON με PIN, επαληθεύσιμα αντίγραφα .plk, Widget και Android TV.

🛡️ 100% ΤΟΠΙΚΟ ΑΠΟΡΡΗΤΟ:
Χωρίς διαφημίσεις, χωρίς τηλεμετρία, χωρίς διαφημιστικό ID και χωρίς λογαριασμούς cloud. Τα δεδομένα σας μένουν πάντα στη συσκευή σας.

────────────────────────────────────────
ΓΝΩΣΤΟΠΟΙΗΣΗ ΧΡΗΣΗΣ ACCESSIBILITY SERVICE API
────────────────────────────────────────
Το PureLock χρησιμοποιεί το AccessibilityService API αποκλειστικά για τη βασική λειτουργία Κλειδώματος Εφαρμογών (App Shield).

• Χρήση: Παρακολουθεί αλλαγές παραθύρων (TYPE_WINDOW_STATE_CHANGED) μόνο για να εντοπίζει πότε ανοίγει μια προστατευμένη εφαρμογή και να εμφανίζει άμεσα την οθόνη κλειδώματος (PIN, Μοτίβο, Knock Code ή Βιομετρικά).
• Απόρρητο: Το PureLock ΔΕΝ διαβάζει, ΔΕΝ καταγράφει και ΔΕΝ αποκτά πρόσβαση σε περιεχόμενο οθόνης, πληκτρολογήσεις, κωδικούς ή προσωπικά μηνύματα (το canRetrieveWindowContent είναι απενεργοποιημένο).
• Μηδενική συλλογή δεδομένων: Το PureLock δεν συλλέγει, δεν ανεβάζει ούτε μεταδίδει τα δεδομένα του θησαυροφυλακίου, τη χρήση εφαρμογών ή τα διαπιστευτήριά σας.

Η άδεια είναι προαιρετική, ζητείται μόνο για το App Shield και μπορεί να αλλάξει ανά πάσα στιγμή στις Ρυθμίσεις Προσβασιμότητας."""
    },
    {
        "locale": "iw-IL",
        "language": "Hebrew (Israel)",
        "title": "PureLock: נעילה ללא פרסומות",
        "short_desc": "נעילת אפליקציות לא מקוונת, כספת AES-256, 2FA ותמונות. ללא פרסומות או ענן.",
        "full_desc": """PureLock היא חבילת פרטיות ללא פרסומות, נעילת אפליקציות וכספת מוצפנת לא מקוונת להגנה על האפליקציות, הסיסמאות, קודי 2FA, תמונות פרטיות והערות שלך במכשיר בלבד עם SQLCipher AES-256 ו-Android Keystore.

🔒 תכונות עיקריות:
• מגן אפליקציות (App Shield) ותזמונים: נעל אפליקציות עם PIN, דפוס 3×3 (שביל נסתר), קוד הקשה או ביומטריה, עם לוחות זמנים לפי אפליקציה ומקלדת אקראית.
• כספת מוצפנת, 2FA והיסטוריית סיסמאות: שמור סיסמאות, הערות, כרטיסים וקודי 2FA TOTP חיים (כולל QR otpauth:// לא מקוון) ב-SQLCipher AES-256 ו-Android Keystore AES-256-GCM. כולל בדיקת חוזק, שחזור סיסמאות קודמות בלחיצה אחת וסל מיחזור אוטומטי.
• כספת תמונות פרטיות: הסתר תמונות דרך Android Photo Picker ללא הרשאות אחסון, מוצפנות מקומית ב-AES-256-GCM (.nomedia).
• הגנה אקטיבית והסוואה: השהיית ניסיונות כושלים, חסימת צילומי מסך (FLAG_SECURE), מחשבון פעיל, התרסקות מדומה, ניעור לנעילה ו-PIN חירום.
• תיעוד פורצים וביקורת SHA-256: יומן אבטחה מקומי, אימות שלמות SHA-256 וייצוא CSV.
• מילוי אוטומטי, CSV וגיבויי .plk: Autofill לא מקוון מאומת, ייבוא CSV (Chrome, Bitwarden, 1Password), ייצוא CSV/JSON מוגן PIN, גיבויי .plk עם אימות, ווידג׳ט ותמיכה ב-Android TV.

🛡️ פרטיות מקומית 100%:
ללא פרסומות, ללא טלמטריה, ללא מזהה פרסום וללא חשבונות ענן. הכספת והיומנים שלך לעולם לא עוזבים את המכשיר.

────────────────────────────────────────
גילוי נאות לשימוש ב-ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock משתמש ב-AccessibilityService API אך ורק כדי לספק את תכונת הליבה של נעילת אפליקציות (App Shield).

• אופן השימוש: מנטר שינויי חלון (TYPE_WINDOW_STATE_CHANGED) בלבד כדי לזהות מתי נפתחת אפליקציה מוגנת ולהציג מיד את מסך הנעילה המאובטח (PIN, דפוס, קוד הקשה או ביומטריה).
• פרטיות ואבטחה: PureLock אינו קורא, מתעד או ניגש לתוכן המסך, הקלדות, סיסמאות או הודעות אישיות (canRetrieveWindowContent מושבת).
• אפס איסוף נתונים: PureLock אינו אוסף, מעלה או משדר את נתוני הכספת, השימוש באפליקציות או פרטי ההתחברות שלך.

הרשאה זו היא אופציונלית, מתבקשת רק בעת הפעלת App Shield וניתנת לשינוי בכל עת בהגדרות הנגישות."""
    },
    {
        "locale": "ms",
        "language": "Malay",
        "title": "PureLock: Kunci Tanpa Iklan",
        "short_desc": "Kunci app luar talian, peti AES-256, 2FA & foto peribadi. Tiada iklan atau awan.",
        "full_desc": """PureLock ialah suit privasi bebas iklan, pengunci aplikasi dan peti besi disulitkan luar talian untuk melindungi aplikasi, kata laluan, kod 2FA, foto peribadi dan nota pada peranti anda dengan SQLCipher AES-256 dan Android Keystore.

🔒 CIRI UTAMA:
• Perisai App (App Shield) & Jadual: Kunci sebarang app dengan PIN, Corak 3×3 (jejak tersembunyi), Kod Ketuk 4-Kuadran atau Biometrik, dengan jadual masa setiap app dan pad kekunci rawak.
• Peti Besi Disulitkan, 2FA & Sejarah Kata Laluan: Simpan kata laluan, nota, kad dan kod 2FA TOTP langsung (dengan QR otpauth:// luar talian) dalam SQLCipher AES-256 dan Android Keystore AES-256-GCM. Termasuk audit entropi, sejarah kata laluan dengan undur balik satu ketikan dan tong sampah automatik.
• Peti Besi Foto Peribadi: Sembunyikan foto melalui Android Photo Picker tanpa kebenaran storan, disulitkan secara tempatan dengan AES-256-GCM (.nomedia).
• Pertahanan Aktif & Samaran: Kelewatan cubaan salah progresif, sekatan tangkapan skrin (FLAG_SECURE), Kalkulator berfungsi, ralat palsu, goncang untuk kunci dan PIN Kecemasan.
• Rekod Penceroboh & Audit SHA-256: Log keselamatan tempatan, semakan integriti SHA-256 dan eksport CSV.
• Autoisi, Migrasi CSV & Sandaran .plk: Autoisi luar talian terautentikasi, import CSV (Chrome, Bitwarden, 1Password), eksport CSV/JSON ber-PIN, sandaran .plk dengan pengesah, Widget dan Android TV.

🛡️ JAMINAN PRIVASI 100% TEMPATAN:
Tiada iklan, tiada telemetri, tiada ID pengiklanan dan tiada akaun awan. Peti besi dan log anda tidak pernah meninggalkan peranti anda.

────────────────────────────────────────
PENGGUNAAN & PENDEDAHAN ACCESSIBILITY SERVICE API
────────────────────────────────────────
PureLock menggunakan AccessibilityService API semata-mata untuk fungsi teras Pengunci Aplikasi (App Shield).

• Cara Penggunaan: Memantau perubahan tetingkap (TYPE_WINDOW_STATE_CHANGED) hanya untuk mengesan apabila aplikasi dilindungi dibuka dan memaparkan skrin kunci selamat dengan segera (PIN, Corak, Kod Ketuk atau Biometrik).
• Privasi Data: PureLock TIDAK membaca, merakam atau mengakses kandungan skrin, ketikan kekunci, kata laluan atau mesej peribadi (canRetrieveWindowContent dinyahdayakan).
• Sifar Pengumpulan Data: PureLock tidak mengumpul, memuat naik atau menghantar data peti besi, penggunaan aplikasi atau bukti kelayakan anda.

Kebenaran ini adalah pilihan, hanya diminta apabila App Shield diaktifkan dan boleh diubah pada bila-bila masa dalam Tetapan Kebolehcapaian."""
    },
    {
        "locale": "fil",
        "language": "Filipino",
        "title": "PureLock: App Lock, Walang Ads",
        "short_desc": "Offline app lock, AES-256 vault, 2FA at pribadong larawan. Walang ads o cloud.",
        "full_desc": """Ang PureLock ay isang pribadong security suite na walang ads, app locker, at offline encrypted vault upang protektahan ang iyong mga app, password, 2FA code, pribadong larawan, at tala sa iyong device gamit ang SQLCipher AES-256 at Android Keystore.

🔒 PANGUNAHING TAMPOK:
• App Shield (App Lock) at Mga Iskedyul: I-lock ang mga app gamit ang PIN, 3×3 Pattern (nakatagong guhit), 4-Quadrant Knock Code, o Biometrics, na may iskedyul bawat app at hinalong PIN keypad.
• Naka-encrypt na Vault, 2FA at Kasaysayan ng Password: I-save ang mga password, tala, card, at live na 2FA TOTP (may offline otpauth:// QR) sa SQLCipher AES-256 at Android Keystore AES-256-GCM. May audit ng lakas ng password, kasaysayan ng password na may 1-tap rollback, at auto-purge Trash.
• Pribadong Photo Vault: Itago ang mga sensitibong larawan gamit ang Android Photo Picker nang walang storage permissions, naka-encrypt nang lokal gamit AES-256-GCM (.nomedia).
• Aktibong Depensa at Pagkukubli: Progresibong pagkaantala laban sa hula, harang sa screenshot (FLAG_SECURE), gumaganang Calculator, pekeng pag-crash, pag-alog para i-lock, at Duress PIN.
• Tala ng Nanghimasok at Audit na SHA-256: Lokal na security log, SHA-256 integrity check, at CSV export.
• Offline Autofill, CSV at .plk Backup: Autentikadong lokal na Autofill, CSV import (Chrome, Bitwarden, 1Password), PIN-protected CSV/JSON export, beripikadong .plk backup, Widget, at Android TV.

🛡️ 100% LOKAL NA PRIBASYA:
Walang ads, walang analytics o telemetry SDK, walang Advertising ID, at walang cloud account. Hindi umaalis sa device mo ang iyong data.

────────────────────────────────────────
PAGGAMIT AT PAGHAHAYAG NG ACCESSIBILITY SERVICE API
────────────────────────────────────────
Ginagamit ng PureLock ang AccessibilityService API para lamang sa pangunahing tampok na App Lock (App Shield).

• Paano Ito Ginagamit: Sinusubaybayan lamang ang mga kaganapan sa pagbabago ng window (TYPE_WINDOW_STATE_CHANGED) upang matukoy kapag binuksan ang protektadong app at agad na ipakita ang lock screen (PIN, Pattern, Knock Code, o Biometrics).
• Proteksyon sa Pribasya: HINDI nagbabasa, kumukuha, o sumusuri ang PureLock ng nilalaman ng screen, mga pinindot sa keyboard, password, o personal na mensahe (naka-off ang canRetrieveWindowContent).
• Walang Pangongolekta ng Data: Hindi nangongolekta, nag-a-upload, o nagpapadala ang PureLock ng iyong vault data, paggamit ng app, o mga kredensyal.

Opsyonal ang pahintulot na ito, hinihiling lamang kapag pinagana ang App Shield, at maaaring baguhin anumang oras sa Accessibility Settings ng iyong device."""
    }
]

# Strict Google Play Console length & policy compliance validation
FORBIDDEN_CLAIMS = [
    r"no internet permission",
    r"without internet permission",
    r"sin permiso de internet",
    r"sem nenhuma permissão de internet",
    r"sans aucune permission internet",
    r"ohne internetberechtigung",
    r"senza autorizzazioni internet",
    r"без разрешения на доступ к интернету",
    r"インターネット通信権限",
    r"인터넷 권한",
    r"没有任何联网权限",
    r"無任何網路連線權限",
    r"không yêu cầu quyền truy cập internet",
    r"tanpa izin akses internet",
    r"कोई इंटरनेट अनुमति नहीं",
    r"internet izni olmadan",
    r"ไม่มีการขอสิทธิ์เข้าถึงอินเทอร์เน็ต",
    r"لا يطلب أي إذن للوصول للإنترنت",
]

FORBIDDEN_TITLE_BUZZWORDS = [
    r"\bfree\b",
    r"\bad-free\b",
    r"\bbest\b",
    r"#1",
    r"\btop\b",
]

errors = []
seen_locales = set()
for item in listings:
    locale = item["locale"]
    if locale in seen_locales:
        errors.append(f"Duplicate locale: {locale}")
    seen_locales.add(locale)

    t_len = len(item["title"])
    s_len = len(item["short_desc"])
    f_len = len(item["full_desc"])
    if t_len == 0 or t_len > 30:
        errors.append(f"Invalid Title length in {locale}: {t_len} chars ('{item['title']}')")
    if s_len == 0 or s_len > 80:
        errors.append(f"Invalid Short Desc length in {locale}: {s_len} chars ('{item['short_desc']}')")
    if f_len == 0 or f_len > 4000:
        errors.append(f"Invalid Full Desc length in {locale}: {f_len} chars")
    if "TYPE_WINDOW_STATE_CHANGED" not in item["full_desc"]:
        errors.append(f"Missing TYPE_WINDOW_STATE_CHANGED disclosure in {locale}")
    if "canRetrieveWindowContent" not in item["full_desc"]:
        errors.append(f"Missing canRetrieveWindowContent disclosure in {locale}")

    for pat in FORBIDDEN_TITLE_BUZZWORDS:
        if re.search(pat, item["title"], re.IGNORECASE):
            errors.append(f"Forbidden Play buzzword ('{pat}') in title for {locale}: '{item['title']}'")

    combined = f"{item['title']}\n{item['short_desc']}\n{item['full_desc']}".lower()
    for pat in FORBIDDEN_CLAIMS:
        if re.search(pat, combined, re.IGNORECASE):
            errors.append(f"Forbidden inaccurate permission claim ('{pat}') found in {locale}")

if errors:
    for err in errors:
        print("ERROR:", err)
    sys.exit(1)

csv_path = "store_listing.csv"
fieldnames = [
    "Language / Locale",
    "Language Name",
    "Title (<=30)",
    "Short Description (<=80)",
    "Full Description (<=4000)",
]

with open(csv_path, "w", newline="", encoding="utf-8-sig") as f:
    writer = csv.writer(f)
    writer.writerow(fieldnames)
    for item in listings:
        writer.writerow([
            item["locale"],
            item["language"],
            item["title"],
            item["short_desc"],
            item["full_desc"],
        ])

print(f"Successfully generated {csv_path} with {len(listings)} validated languages!")
