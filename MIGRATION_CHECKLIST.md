# SB Radar V8 — checklist

- [x] Inventariat prin API 35 Workers, 4 baze D1 și două cozi suspendate.
- [x] Verificat bundle cu istoricul Git și calculat SHA-256.
- [x] Verificat restauratorul SQLite offline cu date de test și mod WAL.
- [x] Închis și verificat backupul privat al tuturor scripturilor și metadatelor.
- [ ] Verificat alocările și eligibilitatea efectivă a tenancy-ului Oracle, inclusiv rețea și disc.
- [ ] Creat VM ARM în Frankfurt numai la cost incremental zero.
- [ ] Confirmat costul incremental al exporturilor D1; exportat patru dumpuri, calculat checksum și transferat privat.
- [ ] Restaurat datele reale și comparat tabele, indexuri și integritate pe Oracle.
- [ ] Migrat ingestie, SSE, cache, cozi, SQLite WAL și recovery; testat latența și fallback.
- [ ] Verificat exact cele două filtre active, API, Android, UI, decontări și deduplicare.
- [ ] Configurat FCM privat și testat livrarea pe dispozitiv. Verificat reverse proxy, limite, watchdog și backup rotativ.
- [ ] Validat end-to-end, cost și DNS înainte de activare. Păstrat infrastructura veche.
