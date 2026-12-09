# Uitleg K12 – Favorieten

Branch: `feature/favorieten` (vanaf `main`, commit c52b7a4). Niets gecommit of gepusht.
`gradlew.bat assembleDebug` lukt zonder fouten en zonder nieuwe waarschuwingen.

## 1. Overzicht

### Nieuwe bestanden
| Bestand | Wat |
|---|---|
| `data/FavoriteRepository.kt` | Kleine laag tussen de ViewModels en de DAO. Haalt telkens de ingelogde gebruiker op; niemand ingelogd = lege lijst / `false` / niets doen. |
| `ui/favorites/FavoritesViewModel.kt` | `FavoritesUiState` + ViewModel van de tab. Zet de Room-Flow om in een `StateFlow` met `stateIn`, en verwijdert een favoriet. |
| `res/drawable/ic_favorite_filled.xml` | Hetzelfde hartje als `ic_tab_favorites`, maar gevuld in plaats van alleen een rand. |

### Gewijzigde bestanden (van mij)
| Bestand | Wat |
|---|---|
| `ui/favorites/FavoritesScreen.kt` | De placeholder is vervangen door het echte scherm: kop, spinner, leeg scherm, lijst met `FavoriteStoreCard` en de uitleg onderaan. Met twee `@Preview`s. |
| `ui/theme/Color.kt` | Nieuwe kleur `FavoriteHeart` (oranjerood `#C2410C`). |
| `res/values/strings.xml` | Blok `<!-- Favorieten (K12) -->` met `favorites_empty_title`, `favorites_hint` en `action_unfavorite`. |

### Wijzigingen in de bestanden van je teamgenoot (`ui/bagdetail`)
Alles is gemarkeerd met de commentaar **"K12 (Mohamed)"**.

**`BagDetailViewModel.kt`**
- `BagDetailUiState` kreeg `isFavorite: Boolean = false`.
- Constructor: extra parameter `favoriteRepository`; de `Factory` geeft hem mee met de DAO uit `AppDatabase`.
- `loadStore(...)`: één extra regel `loadedStore = store`.
- `onBagUpdate(...)`: één extra regel `observeFavorite(bag.storeId)`.
- Nieuwe functies `observeFavorite(storeId)` (privé, start maar één keer) en `onFavoriteClick()`.

**`BagDetailScreen.kt`**
- Parameter `onFavoriteClick` uit `BagDetailScreen` gehaald (niemand gaf hem mee); nu `viewModel::onFavoriteClick`.
- Het hartje: gevuld en oranjerood als `state.isFavorite`, anders leeg. `contentDescription` wisselt mee.
- `RoundIconButton` kreeg een optionele parameter `tint` (standaard dezelfde kleur als vroeger, dus de terugknop blijft gelijk).
- De `@Preview` compileert nog zonder aanpassing.

### `git status`
```
 M app/src/main/java/com/example/mobiledevelopmentproject/ui/bagdetail/BagDetailScreen.kt
 M app/src/main/java/com/example/mobiledevelopmentproject/ui/bagdetail/BagDetailViewModel.kt
 M app/src/main/java/com/example/mobiledevelopmentproject/ui/favorites/FavoritesScreen.kt
 M app/src/main/java/com/example/mobiledevelopmentproject/ui/theme/Color.kt
 M app/src/main/res/values/strings.xml
?? app/src/main/java/com/example/mobiledevelopmentproject/data/FavoriteRepository.kt
?? app/src/main/java/com/example/mobiledevelopmentproject/ui/favorites/FavoritesViewModel.kt
?? app/src/main/res/drawable/ic_favorite_filled.xml
?? UITLEG-K12.md
```

### `git diff --stat` (enkel gewijzigde bestanden, nieuwe bestanden tellen hier niet mee)
```
 .../ui/bagdetail/BagDetailScreen.kt                |  21 +-
 .../ui/bagdetail/BagDetailViewModel.kt             |  53 +++-
 .../ui/favorites/FavoritesScreen.kt                | 273 ++++++++++++++++++++-
 .../mobiledevelopmentproject/ui/theme/Color.kt     |   3 +
 app/src/main/res/values/strings.xml                |   5 +
 5 files changed, 339 insertions(+), 16 deletions(-)
```

## 2. Hoe het samenwerkt

**Heen: hartje op het pakket → winkel in de tab**
```
Tik op hartje (BagDetailScreen)
   │
   ▼
BagDetailViewModel.onFavoriteClick()      isFavorite = false → add(...)
   │
   ▼
FavoriteRepository.add(storeId, naam, categorie, adres)   + userId + addedAt = nu
   │
   ▼
FavoriteStoreDao.add()  (@Upsert)
   │
   ▼
Room-tabel favorite_stores  ── verandert ──┐
                                            │ Room merkt het zelf
              ┌─────────────────────────────┴──────────────┐
              ▼                                            ▼
getFavorites(userId) Flow                    isFavorite(storeId, userId) Flow
stuurt nieuwe lijst                          stuurt true
              │                                            │
              ▼                                            ▼
FavoritesViewModel.uiState                   BagDetailViewModel: isFavorite = true
              │                                            │
              ▼                                            ▼
FavoritesScreen toont de kaart               hartje wordt gevuld en oranjerood
```

**Terug: hartje in de tab → hartje op het detail weer leeg**
```
Tik op hartje (FavoriteStoreCard) → FavoritesViewModel.onRemoveFavorite(storeId)
 → FavoriteRepository.remove → FavoriteStoreDao.remove (DELETE)
 → tabel verandert → getFavorites stuurt een lijst zonder die winkel (kaart verdwijnt)
                   → isFavorite stuurt false (open je het pakket, dan is het hartje leeg)
```
Het belangrijkste: **niemand hoeft "ververs" te zeggen**. Beide schermen luisteren naar dezelfde tabel.

## 3. Leesvolgorde

1. `data/local/FavoriteStore.kt` r. 7–16 – de tabel (sleutel storeId + userId).
2. `data/local/FavoriteStoreDao.kt` r. 11–22 – de vier queries.
3. `data/FavoriteRepository.kt` r. 16–52 – `observeFavorites` (r. 22), `observeIsFavorite` (r. 28), `add` (r. 34), `remove` (r. 48).
4. `ui/favorites/FavoritesViewModel.kt` – `FavoritesUiState` (r. 17), `uiState` met `stateIn` (r. 28–39), `onRemoveFavorite` (r. 42), `Factory` (r. 48–56).
5. `ui/favorites/FavoritesScreen.kt` – `FavoritesScreen` met de `when` (r. 58–109), `FavoriteStoreCard` (r. 130), `categoryAndAddress` (r. 183), `EmptyFavoritesContent` (r. 197).
6. `ui/bagdetail/BagDetailViewModel.kt` – `isFavorite` (r. 78), `observeFavorite` (r. 180–191), `onFavoriteClick` (r. 193–210), `Factory` (r. 301–302).
7. `ui/bagdetail/BagDetailScreen.kt` – doorgeven (r. 106), het hartje (r. 143–148), `RoundIconButton` met `tint` (r. 495–519).

## 4. Begrippen

- **Room**: een laag boven SQLite (de database op de telefoon).
  - `@Entity`: een klasse wordt een tabel; elk veld een kolom.
  - `@Dao`: een interface met de queries. Room schrijft zelf de code erachter.
  - `@Upsert`: "insert of update". Bestaat de rij al (zelfde sleutel), dan wordt ze overschreven in plaats van een fout te geven. Twee keer op het hartje tikken geeft dus geen crash.
  - **`Flow` uit een `@Query`**: Room voert de query opnieuw uit telkens de tabel verandert, en stuurt het nieuwe resultaat. Daarom werken de tab en het hartje "live".
- **Samengestelde primaire sleutel (storeId + userId)**: de opgave zegt `storeId (PK)`. Maar dan kan maar één gebruiker op het toestel een winkel als favoriet hebben. Met storeId + userId samen als sleutel heeft elke gebruiker zijn eigen favorieten, en kan dezelfde winkel bij twee gebruikers favoriet zijn.
- **`stateIn`**: maakt van een gewone `Flow` een `StateFlow` (heeft altijd een huidige waarde, hier eerst "laden"). Het scherm leest die met `collectAsStateWithLifecycle`.
- **`SharingStarted.WhileSubscribed(5_000)`**: de query loopt zolang het scherm kijkt, plus 5 seconden. Een rotatie duurt korter, dus de query start niet opnieuw. Ga je echt weg, dan stopt ze.
- **`viewModelFactory` en `APPLICATION_KEY`**: een ViewModel met parameters kan Android niet zelf maken. De `Factory` zegt hoe. Room heeft een `Context` nodig; via `APPLICATION_KEY` krijgen we de `Application` (die leeft zo lang als de app, dus geen geheugenlek).
- **Waarom geen DAO in een composable**: een composable wordt heel vaak opnieuw uitgevoerd (bij elke wijziging, bij rotatie). Dan zou je telkens opnieuw queries starten. Ook overleeft de data een rotatie niet, en kun je het scherm niet meer los testen of previewen. Daarom: scherm → ViewModel → Repository → DAO (MVVM).

## 5. Keuzes (om te verdedigen)

- **Favorieten per gebruiker**: twee klanten op één toestel zien elkaars favorieten niet. Daarvoor de extra kolom `userId` in de sleutel.
- **Extra veld `category`**: de opgave noemt enkel name, address, addedAt. Het ontwerp toont "Bakker · ...", dus de categorie moet bewaard worden. We bewaren de Firestore-waarde (`bakery`) en maken er pas in het scherm "Bakker" van via `StoreCategory`, zodat het ook werkt als de app in een andere taal staat.
- **De `FavoriteRepository`-laag**: twee ViewModels gebruiken de favorieten. Zo staat de logica (welke gebruiker, niets doen als niemand ingelogd is, `addedAt` invullen) op één plaats.
- **Het hartje enkel op het detailscherm**: daar staat het al in het ontwerp (scherm 05) en daar zijn naam, categorie en adres van de winkel al geladen. Op de lijstkaarten in Ontdekken staat in het ontwerp geen hartje.
- **Adres = het volledige adres van het detailscherm** ("Bruul 42, 2800 Mechelen"). Tik je op het hartje nog vóór de winkel geladen is, dan wordt het adres leeg bewaard en toont de kaart enkel de categorie (of enkel de naam).

## 6. Testen in de emulator

1. Log in als **klant** → tab **Favorieten** → leeg scherm: groene cirkel met hartje, "Nog geen favorieten" en de uitleg.
2. Tab **Ontdekken** → open een pakket → tik op het hartje (rechtsboven) → het wordt gevuld en oranjerood.
3. Terug → tab **Favorieten** → de winkel staat er, met bv. "Bakker · Bruul 42, 2800 Mechelen", en onderaan de grijze uitleg.
4. Tik daar op het hartje → de winkel verdwijnt (bij de laatste: weer het lege scherm). Open het pakket opnieuw → het hartje is leeg.
5. **Vliegtuigmodus aan** → de tab Favorieten blijft zijn lijst tonen en het hartje op een (al geladen) pakket werkt nog: Room is lokaal.
6. App **helemaal sluiten** (uit de recente apps vegen) en opnieuw openen → de favorieten zijn er nog.
7. **Uitloggen**, inloggen met een **andere klant** → die ziet de favorieten van de eerste niet. Terug inloggen als de eerste → ze zijn er weer.
8. **Scherm draaien** in de tab Favorieten → de lijst blijft staan, geen spinner.
9. Android Studio → **App Inspection → Database Inspector** → database `restje.db` → tabel `favorite_stores`: je ziet storeId, userId, name, category, address en addedAt. Zet "Live updates" aan en tik op een hartje om de rij te zien verschijnen/verdwijnen.

## 7. Voorstel commits

Twee commits, zodat je teamgenoot zijn deel apart ziet:

1. `Toon favoriete winkels in de tab Favorieten (K12)`
   - `data/FavoriteRepository.kt`, `ui/favorites/FavoritesViewModel.kt`, `ui/favorites/FavoritesScreen.kt`, `ui/theme/Color.kt`, `res/drawable/ic_favorite_filled.xml`, `res/values/strings.xml`
2. `Bewaar favoriete winkels met het hartje op het pakketdetail (K12)`
   - `ui/bagdetail/BagDetailViewModel.kt`, `ui/bagdetail/BagDetailScreen.kt`
