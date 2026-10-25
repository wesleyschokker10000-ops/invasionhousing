# InvasionHousing

Huurkamers voor Paper 1.21.4: huren per week (zelf op tijd verlengen), een kluis die je kunt upgraden, vrienden toegang geven, en zelf in te richten meubels (schematics) die met je meeverhuizen.

## Installatie
Vereist: **Paper 1.21.4**, **Vault** + een economy-plugin (bv. EssentialsX) en **WorldEdit 7.3.x** of FAWE.
Optioneel: **FancyNpcs** (receptie- en kamer-NPC; zonder FancyNpcs worden het villagers) en **WorldGuard** (een regio per kamer).

Bouwen: `mvn package` → `target/InvasionHousing-<versie>.jar` in `plugins/`.

## Admin-workflow
1. **Kamers**
   - Eén kamer: selecteer hem met WorldEdit (muren inbegrepen) en doe `/ih room create <id> <prijs>`.
     Deur, kluis (vat/kist), NPC-plek, richting en exit worden automatisch gevonden.
   - Een hele vleugel: selecteer alles en doe `/ih room bulk <prefix> <startprijs> <stap>`. Elke deur met een afgesloten ruimte erachter wordt een kamer.
   - Corrigeren: `/ih room setdoor|setstorage|setnpc|setexit|setfacing|setlabel <id>`.
   - Bouw je de kamer later om, doe dan `/ih room snapshot <id>` (de standaardstaat bij reset).
2. **Meubels**: bouw het meubel, ga op het ankerpunt staan (midden-onder) en doe `//copy`.
   Daarna `/ih furniture create <id> <categorie> <prijs> [tier]` en `/ih furniture set <id> display <naam>`.
3. **Receptie**: `/ih reception create <id>` op je eigen positie.
4. **Zones** (`zones.yml`): elke kamer hoort bij een zone met eigen voor- en nadelen.
   - Kamers indelen: `/ih room setzone <kamer|prefix*> <zone> [force]`, bv. `/ih room setzone vleugelb* penthouse`.
     Kamers die niet aan de grootte-eis van de zone voldoen, worden geweigerd (behalve met `force`).
   - Beheren: `/ih zone list | info <zone> | create <zone> | delete <zone> | default <zone>`,
     en `/ih zone set <zone> <eigenschap> <waarde>`.
   - Instelbaar per zone:
     - toegang en prijs: huur-permissie, prijsvermenigvuldiger
     - grootte: min/max vloeroppervlakte
     - inrichting: extra of minder slots, maximale meubel-tier, toegestane categorieën
     - kluis en leden: extra kluisrijen en -pagina's, max leden
     - deur: onbreekbaar ja/nee/upgrade, extra open-seconden
     - overig: kamer-NPC, % geld terug bij opgeven, gratis licht
   - Standaardzones: **buitenwijk** (goedkoop, maar beperkt en onveilig), **centrum** (normaal) en **penthouse** (VIP, duur, veel voordelen).
   - Permissie voor de penthouse: `invasionhousing.zone.penthouse`.
5. Elke instelling uit `config.yml` kun je ook in-game aanpassen: `/ih config set <pad> <waarde>`.

## Voor spelers
- Klik op de deur van een vrije kamer, of ga naar de receptie: kies daar een zone (met de voor- en nadelen erbij) en dan een kamer.
- `/kamer` of de kamer-NPC opent het menu: verlengen, inrichten, kluis, upgrades, sfeer, leden, naam en opgeven.
- Huur wordt **niet** automatisch verlengd: verleng op tijd met `/kamer verlengen`. Je krijgt waarschuwingen 2 dagen, 1 dag en 1 uur van tevoren.
- Met `/kamer toevoegen <speler>` geef je iemand toegang: die mag je deur openen en (instelbaar) je kluis gebruiken. Met `/kamer verwijderen <speler>` pak je dat weer af, en `/kamer leden` toont wie er toegang heeft. Leden kunnen de kamer niet beheren.
- Inrichten: kies een meubel, kijk waar het moet komen (ghost-preview), linkerklik = draaien, rechterklik = plaatsen, F = stoppen.
  Een meubel dat je nog niet hebt, kun je met shift-klik eerst bekijken in je kamer.
- Je kunt maar 1 kamer tegelijk huren. Opgeven geeft geld terug voor de resterende tijd.
  Kluisinhoud gaat bij opgeven of verlopen naar de receptie, waar het 7 dagen bewaard blijft.
  Meubels, inrichting en upgrades gaan mee naar je volgende kamer.

## Permissies
| Permissie | Standaard | |
|---|---|---|
| `invasionhousing.use` | iedereen | `/kamer` |
| `invasionhousing.admin` | op | `/ih` (inclusief bypass) |
| `invasionhousing.bypass` | op | elke deur/kluis openen, bouwen in kamers (sneak + deur bij een vrije kamer) |

## Testen
- Unit tests: `mvn test`
