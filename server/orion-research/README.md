# ORION AI · backend pentru registrul simulat

Modul izolat pentru GET `/api/orion/research`, fără deploy automat, FCM, pariuri, cron, acces la conturi de pariuri sau modificări în baza curentă. Codul și testele conțin numai date fictive. Registrul public nu este o opțiune: accesul este rezervat dispozitivului proprietarului cu licență activă.

## Contract și integrare

1. Creează doar după aprobare o bază D1 izolată pentru staging. Aplică `schema.sql` acolo și leagă baza ca `ORION_DB`. Nu lega baza principală de acest modul.
2. Integrează pe originea Android existentă, înainte de ramura generică `/api/`. Reutilizează funcțiile serverului `mobileWho` și `hasPrivateAnalytics`, nu autentificarea veche de web push. Nu folosi un token partajat sau căi de fallback care ocolesc licența.

   ```js
   import { makeOrionHandler } from './orion-research/host-adapter.mjs';
   const handleOrion = makeOrionHandler({ mobileWho, hasPrivateAnalytics });
   // În fetch(), înainte de verificarea generică /api/:
   const orion = await handleOrion(request, env);
   if (orion) return orion;
   ```

3. Flag-ul `ORION_RESEARCH_ENABLED` rămâne absent/oprit implicit. `1` îl activează numai în mediul ales. Răspunsurile sunt private și nu se cache-uiesc. Numai datele permise apar în JSON; dovezile brute și identitatea dispozitivului nu sunt trimise.
4. Clientul 2.3.68 primește `source`, `simulation_only`, `updated_at`, `summary`, `metrics`, `pending`, `history`, `sections`. Registru gol: 200, zero și ROI „—”. Serviciu/bază indisponibilă: 503, nu zero. Android 2.3.68 afișează prima pagină (50 din fiecare listă), în timp ce API-ul oferă cursoare pentru paginile următoare. Totalurile vin dintr-un rezumat tranzacțional, nu din pagină. Câmpul `detail` include selecția, cota arhivată și unitatea virtuală, vizibile din APK-ul existent; aceleași valori sunt câmpuri JSON separate. Normalizează timestampurile de la sursă cu `new Date(timestamp).toISOString()` înainte de scriere (UTC cu milisecunde).
5. Runnerul de încredere folosește `writer.mjs`, nu un endpoint de scriere. Predicțiile sunt înscrise cu timpul bazei și nu se rescriu. Adaugă decontare numai pentru rezultat regulamentar verificat sau anulare confirmată. Corecțiile de rezultat se adaugă ca rânduri noi cu propria dovadă. La o scriere cu rezultat incert, verifică mai întâi dacă rândul există; nu repeta fără verificare. Nu reînregistra retroactiv pilotul din registrul privat: începe cohorte noi sau construiește separat o vizualizare de arhivă etichetată.

## Verificare și revenire

- `node --test server/orion-research/route.test.mjs` (Node 24, SQLite în memorie). Acoperă autentificarea, accesul proprietarului, flag oprit, stare goală vs indisponibilă, paginare, ROI, decontare și corecții, și registru fără editări retroactive.
- Test local Cloudflare workerd/D1: instalează izolat `miniflare@4.20260730.0`, apoi rulează `ORION_MINIFLARE_ROOT=/cale/absoluta/catre/package.json node server/orion-research/workerd-smoke.mjs`. Testul folosește exclusiv o bază locală în memorie și un dispozitiv fictiv.
- În staging: aplică schema, probează acces absent/revocat/activ, verifică rezultatele și apoi deschide tabul ORION pe un dispozitiv de test. Testează întâi cu un dispozitiv de test, fără tokenuri copiate în cod sau loguri.
- Înainte de orice publicare: salvează versiunea și configurarea Worker-ului și exportă baza ORION dacă există; compară configurația de staging cu cea de producție. Nu combina această publicare cu update-uri ale filtrelor.
- Dacă e nevoie de rollback: oprește flag-ul, revino la versiunea Worker anterioară și păstrează registrul D1 și backup-ul. Nicio comandă de ștergere nu face parte din rollback.

ROI folosește o unitate virtuală per observație și împarte profitul net doar la WIN+LOSS. VOID și PENDING nu consumă expunerea decontată. ROI este descriptiv, nu dovadă de avantaj financiar.
