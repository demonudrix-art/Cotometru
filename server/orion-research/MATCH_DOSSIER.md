# Fișă de meci înainte de simularea ORION

**Stare:** inventar numai citire și propunere de contract. Nu modifică selecții sau producția, nu accesează conturi și nu adaugă servicii. O fișă incompletă arată ce lipsește; nu atribuie informații unui alt meci din aceeași ligă.

## Date existente și verificare

| Câmp | Sursa disponibilă | Ce putem afirma |
| --- | --- | --- |
| Identitatea și startul | `event_catalog`, cheia `event_id`, ID echipe, competiție, nivel și `kickoff_utc` | Identificare înainte de a asocia surse, fără potrivire doar după nume |
| H2H și ultimele rezultate | `event_catalog` + `match_results` verificat, indexuri ID echipă + kickoff | Istoric de jocuri observate, nu istoric complet; se caută ambele orientări acasă/deplasare |
| Echipa de start și formule recente | Niciun câmp structurat de lot în inventarul D1; opt probe de `stats_json` oferă scoruri, cartonașe, cornere și reprize | Se adaugă numai din foaia oficială sau clubul/competiția exactă; lotul convocat și formula probabilă nu sunt XI confirmat |
| Golden News | `sb_news_items_v1`; context auxiliar din `sb_news_coach_context_v1` | Folosește doar `MANUAL_VERIFIED` cu `late=0` și disponibilitate anterior cutoff; textul relatat rămâne relatare, nu confirmare de federație; contextul antrenorului nu e formulă |
| Stadion, vreme și arbitru | Niciun câmp structurat dedicat în D1 | Stadion/neutralitate și arbitru din sursa oficială a competiției; vremea de la serviciul meteorologic local, ancorată la ora și locul meciului; prognoza nu e observație |

Probă la 07:20 UTC, 3 decembrie 2026: D1 a returnat ultimele 3/3 rezultate verificate pentru Ispe–Shan, 4/4 pentru Kitchee–Kuching și 5/4 pentru Pakhtakor–Sogdiyona, dar zero H2H/știri verificate pe acele ID-uri. Acest „zero în arhivă” nu înseamnă „n-au jucat”: [AFC confirmă Kuching–Kitchee 1–1](https://www.the-afc.com/en/club/afc_champions_league_two.html/news/group-h-kuching-city-fc-mas-1-1-kitchee-sc-hkg), iar [programul AFC indică Mong Kok Stadium](https://assets.the-afc.com/2026-27_ACL_Two/Downloads/AFC-Champions-League-Two-202627-Group-Stage-Match-Schedule-23nov.pdf#page=8) pentru meciul din 3 decembrie. Nu au fost verificate actualele XI sau arbitrul pentru acel meci. [AFC publică regulile de depunere a foii](https://assets.the-afc.com/downloads/tournament-regulations/AFC-Champions-League-Two-2026-27-Competition-Regulations-Jun18upd.pdf#page=36), dar depunere nu înseamnă publicare. [HKO publică meteo deschisă](https://www.hko.gov.hk/en/abouthko/opendata_intro.htm), fără a garanta rezoluție la nivelul gazonului.

## Contract de date

Propunere de secțiune în fișa ORION, **nu endpoint nou obligatoriu**. Publică doar un rezumat scurt în tabul privat; fără ținte comerciale și linkuri de pariere. Disponibilitate: `CONFIRMED`, `REPORTED`, `NOT_FOUND`, `CONFLICTING`, `STALE`, `NOT_CHECKED`.

```json
{
  "schema_version": 1,
  "event_id": 123,
  "as_of_utc": "2026-12-03T07:20:00.000Z",
  "kickoff_utc": "2026-12-03T12:15:00.000Z",
  "fields": {
    "h2h": {"state":"NOT_FOUND","archive_count":0,"limit":5},
    "recent_form": {"state":"CONFIRMED","home_count":4,"away_count":4,"limit":5},
    "starting_xi": {"state":"NOT_FOUND","home":null,"away":null},
    "recent_lineups": {"state":"NOT_CHECKED","home":[],"away":[]},
    "golden_news": {"state":"NOT_FOUND","total_verified":0,"items":[]},
    "venue": {"state":"CONFIRMED","name":"Mong Kok Stadium"},
    "weather": {"state":"NOT_CHECKED","kind":null},
    "referee": {"state":"NOT_CHECKED","name":null}
  },
  "evidence": [
    {"field":"venue","source_type":"COMPETITION","source_url":"https://example.invalid/fixture",
     "issued_utc":null,"first_seen_utc":"2026-12-03T07:19:00.000Z",
     "scope":"same fixture + kickoff","confidence":"CONFIRMED"}
  ]
}
```

Dovada are minimum sursă, nivel (competiție, club, serviciu meteo, arhivă D1, presă), `first_seen_utc`, `issued_utc` dacă există și marcajul corect confirmat/relatat. Pentru XI păstrează 11 jucători ai fiecărei echipe, sursa publică exactă și ora; nu amesteca rezervele. La vreme păstrează `forecast_for_utc`, `issued_utc`, tipul unităților, stadionul/orașul și rezoluția (oraș, district, punct). La o modificare de start/teren, refolosește ID-ul doar după verificare și generează un nou instantaneu. Un arbitru publicat pentru o partidă istorică nu se mută în cea curentă.

## Reutilizare cu cost mic

- Pentru fiecare candidat deja eligibil, maximum 5 confruntări/echipă, 2 formule istorice/echipă dacă există, 3 știri verificate și o singură prognoză per stadion + oră. Începe cu cel mult 2 fișe o dată; nu introduce cron/news scrape separat.
- Pleacă de la ID-urile din catalog; pentru formă citește aceeași echipă în ambele roluri după indexurile `idx_momentum_home_ko_v2` și `idx_momentum_away_ko_v2`, luând 12 candidați/rol înainte de verificarea rezultatului. H2H folosește 8 candidați pentru fiecare orientare, 18 luni, apoi 5 confirmate. Probe reale: 8–9 citiri H2H, 11–20/echipă, 1 per fixture fără știri. Nu expandează bugetul pentru a forța 5 rezultate.
- Păstrează strict limita temporală: `event_catalog.first_seen_utc`, `match_results.checked_utc`, `sb_news_items_v1.first_seen_utc` și data sursei dacă este cunoscută trebuie să fie cel mult cutoff. Exclude starturi la egalitate și marchează neclaritățile. Dacă arhiva are numai ultima revizie a verificării, omite rândul în replay când aceasta e ulterioară; nu recupera „din viitor” prin data reală a evenimentului.
- Folosește revistele News Intelligence și paginile publice ale federațiilor/liga/clubului pentru lipsuri; o verificare manuală legată de fixture, nu scraping continuu sau feed plătit. Reconfirmă XI doar dacă a fost publicat/observat înainte de verdict.
- Îngheață fișa și dovada înainte de verdict. Pentru varianta de cercetare care impune o fișă completă, lipsa unui câmp critic înseamnă „ABȚINERE – date insuficiente”, nu cote fabricate sau înlocuirea analizei. Comparație prospectivă: lot bază, lot cu context verificat și numărul abținerilor, fiecare raportat separat; nicio concluzie de profit din probe istorice mici.

## Ordinea implementării

Mai întâi afișaj doar citire cu proveniență și stări; apoi un pilot cu limită de acoperire; abia după ce datele sunt urmărite reproductibil, testează dacă contextul adaugă informație la referința existentă. Nicio schimbare retrospectivă a biletelor ori a filtrelor, nicio modificare live în acest branch.

## Două exemple concrete (scor gazde–oaspeți)

- **Ispe–Shan, 09:00 UTC:** Ispe: 29 nov Ispe–Chinland 2–1; 21 nov Yangon–Ispe 4–3; 30 oct Ispe–Yadanarbon 2–1. Shan: 28 nov Shan–Mahar Sagaing 4–0; 25 nov Shan–Thitsar Arman 4–3; 19 nov Persib–Shan 6–0. H2H, stadion, XI, arbitru și vreme la start nu au fost confirmate din surse primare pentru exemplu.
- **Kitchee–Kuching, 12:15 UTC:** Kitchee: 26 nov Gangwon–Kitchee 3–2; 21 nov Tai Po–Kitchee 1–2; 14 nov Kowloon–Kitchee 1–5. Kuching: 26 nov Kuching–Phnom Penh 3–0; 20 nov Negeri Sembilan–Kuching 0–2; 5 nov Kuching–Gangwon 2–0. H2H AFC 15 oct: Kuching–Kitchee 1–1. Stadionul: Mong Kok. [Prognoza oficială HKO](https://data.weather.gov.hk/weatherAPI/opendata/weather.php?dataType=flw&lang=en) emisă la 14:45 HKT (06:45 UTC), pentru seara de 3 decembrie: predominant noros, vânt slab în zona Hong Kong; nu este o observație pe stadion. XI și arbitru nu sunt verificate aici.

Rezultatele echipelor au fost verificate prin arhiva locală D1 înainte de start, la nivel de rezultat, nu de formulă. În ambele fișe, zero știri Golden News pentru ID-ul exact în acea fereastră nu stabilește absența informației din alte surse.
