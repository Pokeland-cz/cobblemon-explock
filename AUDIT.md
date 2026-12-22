# Audit: Cobblemon ExpLock 2.0+1.8.4

Datum: 22. 12. 2026, commit `729c0d2`. Kapitoly 1–5 popisují stav před opravami, rozhodnutí o nálezech jsou v kapitole 6.

## 1. Shrnutí

Zámek i strop fungují správně: běžný hráč je v čistém Cobblemonu 1.8.4 nemá jak obejít a strop se zastaví přesně na nastaveném levelu ve všech šesti exp skupinách.
Mód je vhodný pro produkci, ale bez přidělených uzlů v LuckPerms ho mohou používat jen operátoři, přestože README tvrdí opak (LOCK-001).
Nález s vysokou závažností není žádný; dva jsou střední (oprávnění, zámek po trade) a tři nízké.

**Jak bylo ověřováno**

- `./gradlew build --rerun-tasks`: **BUILD SUCCESSFUL**, 7 úloh, žádné testy (`test NO-SOURCE`).
- Chování Cobblemonu je čtené ze zdrojů 1.8.4. Všech 5 883 tříd `com/cobblemon` v jaru, proti kterému jsou zdroje vydané, má stejný kontrolní součet jako jar z projektu.
- Výpočet stropu, rušení eventu a pořadí listenerů jsem spustil mimo projekt nad skutečnými třídami módu a Cobblemonu (dále „harness“).
- Ve hře ani na běžícím serveru se netestovalo.

Odkazy `Pokemon.kt`, `CandyItem.kt` apod. míří do zdrojů Cobblemonu 1.8.4, ostatní do tohoto repozitáře.

## 2. Odpovědi na otázky

### Oprávnění

**1. Rozpor README a kódu** [ověřeno] → LOCK-001
`Permissions.require(uzel, 2)` použije hodnotu uzlu, a když není nastavená, vyžaduje OP 2. Běžný hráč bez uzlu tedy `/explock` ani `/explockstatus` nevidí. Původně tam byla úroveň `0`, na `2` ji změnil commit `a57dbc6` („made it a bit cleaner“) a README zůstalo. Doporučuji vrátit `0` u obou uzlů: odpovídá to README a explicitní zákaz v LuckPerms bude platit dál.

### Obejití zámku

**2. Cesty změny exp a levelu** [ověřeno]
Komentář v `ExpLock.java:23` platí pro zisk exp, ne pro přímé nastavení levelu.

| Cesta | Jde přes `addExperience` | Zámek platí |
|---|---|---|
| Boj a Exp. Share (`PokemonBattle.kt:312` → `PlayerBattleActor.kt:62`) | ano | ano |
| Exp. Candy a Rare Candy (`CandyItem.kt:53-62`) | ano | ano, odmítne se už použití |
| `/levelup` (`LevelUp.kt:64`) | ano | ano, ale příkaz nevypíše, že se nic nestalo |
| MoLang funkce pro přidání exp (`PokemonMoLangFunctions.kt:320`) | ano | ano |
| `/pokemonedit … level=` a MoLang aplikace vlastností (`PokemonProperties.kt:422`) | ne | **ne** |
| Listener `LEVEL_UP_EVENT` měnící `newLevel` (`Pokemon.kt:2167`) | jen při level-upu | **ne** |
| Souboje s upraveným levelem (`BattleBuilder.kt`) | ne | netýká se, pracují s kopií Pokémona |

Problém to není. `/pokemonedit` standardně vyžaduje OP 2 a jde o záměrný zásah administrátora. Zbytek vyžaduje datapack nebo jiný mód. Evoluce level nemění.

**3. Jiný listener s prioritou LOWEST** [mechanismus ověřen, konkrétní mód neznám]
Uvnitř jedné priority rozhoduje pořadí registrace, takže listener registrovaný po ExpLocku běží po něm.
- Plný zámek takto obejít nejde: zrušený event se dál nepředává a zrušení nelze vzít zpět.
- Strop obejít jde: v harnessu zbývalo do stropu 1000 exp a pozdější listener je zdvojnásobil na 2000.

Bez konkrétního konfliktního módu nedoporučuji nic měnit. Nižší priorita než LOWEST neexistuje.

### Výpočet stropu

**4. `getExperienceToLevel(cap)`** [ověřeno]

| Pokémon | Vrací | Výsledek |
|---|---|---|
| pod stropem | exp chybějící do začátku levelu `cap` | zisk se ořízne |
| na stropu | 0 | zisk se zruší |
| nad stropem | 0 | zisk se zruší, level se nesníží |

Harness prošel všechny kombinace level < strop ≤ 100, vždy z první a poslední hodnoty exp daného levelu: 9 900 případů na skupinu, 6 skupin, 0 odchylek. Exp skupina se nemění ani evolucí, žádná z 1 025 species v jaru nemá evoluci do jiné skupiny.

**5. Rušení nulového a záporného exp** [ověřeno] → LOCK-003
- Nula: bez dopadu, Pokémon by stejně nic nezískal.
- Záporná hodnota: `addExperience` ji na vstupu odmítne, ale listener nebo datapack (`set_amount`) ji může nastavit až v eventu. Cobblemon s takovým snížením levelu počítá (`Pokemon.kt:2106`), ExpLock ho zablokuje i u odemčeného Pokémona.

**6. Candy těsně pod stropem** [ověřeno]
Spotřebuje se celá, jakmile se započítá aspoň 1 exp (`CandyItem.kt:61`). Příklad: medium_fast, 120 000 exp, strop 50. Z Exp. Candy XL se využije 5 000 exp a 25 000 propadne.
- Více kusů najednou použít nejde, jedno použití spotřebuje jeden kus. Další kus už je na stropu odmítnut a zůstane hráči.
- Rare Candy neztrácí nic, dává přesně exp do dalšího levelu.

Stejně se Cobblemon chová u maximálního levelu, proto to nepovažuji za chybu. Stačí věta v README.

### Data a životní cyklus

**7. Uložení a přežití zámku** [ověřeno ve zdrojích]
`onChange(null)` označí party ke zápisu. Zapisuje se každých 30 s, při odpojení hráče a při vypnutí serveru. Pád serveru tedy může zahodit nejvýše zhruba posledních 30 s, stejně jako u ostatních změn Pokémona.

| Situace | Zámek přežije | Proč |
|---|---|---|
| odpojení, restart | ano | `PersistentData` je součást ukládaného formátu |
| úložiště JSON místo NBT | ano | harness: hodnoty se po převodu přečtou správně |
| PC a zpět, trade | ano | přesouvá se tentýž objekt |
| evoluce | ano | mění se species na témže objektu |
| Shedinja z Nincady | ano, zámek má i kopie | vzniká klonem včetně dat |

**8. Trade** [ověřeno] → LOCK-002
Zámek zůstane. Nový majitel ho pozná jen přes `/explockstatus` nebo podle červené zprávy při použití candy. Po boji nedostane exp ani vysvětlení. Zrušit ho umí přes `/explock <slot>`, ale jen s oprávněním, takže dnes běžný hráč ne.

**9. Příkaz během boje** [ověřeno]
Projeví se hned. Boj pracuje s týmž objektem Pokémona a exp se rozděluje až na jeho konci. Rozhoduje tedy stav zámku při ukončení boje.

### Příkazy a konfigurace

**10. `maxPokemonLevel`** [ověřeno]
Config už je načtený, Cobblemon ho čte při inicializaci a příkazy se registrují až při startu serveru. Hodnota se nečte jen jednou: `/reload` příkazy registruje znovu.
- Po `/cobblemonconfig reload` platí v příkazu starý rozsah až do `/reload` nebo restartu. Při zvýšení maxima ze 100 na 120 tedy `/explock 1 110` zatím neprojde. Kvůli tomu kód měnit nedoporučuji.
- Maximum snížené pod uložený strop nevadí. Pokémona zastaví sám Cobblemon, jen `/explockstatus` dál ukazuje vyšší strop.

**11. Metadata a README** [ověřeno] → LOCK-004, LOCK-005
- `environment: "*"` je správně. Hodnota `server` by mód vyřadila v singleplayeru a na klientovi mód nic nedělá.
- Horní hranice Cobblemonu chybí, takže se mód načte i s 1.9. Zda s ní poběží, nelze vědět. Volitelně lze zapsat `">=1.8+1.21.1 <1.9-"`; ověřil jsem, že to 1.8.x pustí a 1.9 odmítne. Spodní hranice sedí, použité API je i v 1.8.0.
- Odkazy jsou z ukázkového módu a licence nesouhlasí se souborem `LICENSE`.
- README nezná strop, `/explockstatus` ani uzel `explock.status`.

**Výkon:** není co optimalizovat. Handlery jen přečtou několik hodnot z NBT, a to při zisku exp na konci boje, příkazem nebo candy, nikoli každý tick.

## 3. Nálezy

Všechny jsou [ověřeno].

| ID | Závažnost | Místo | Scénář | Oprava |
|---|---|---|---|---|
| LOCK-001 | Střední | `ExpLockCommands.java:32`, `:40`, `README.md:16` | Hráč bez uzlu v LuckPerms a bez OP zadá `/explock 1` a příkaz pro něj neexistuje. README slibuje opak. | Výchozí úroveň `0` |
| LOCK-002 | Střední | `ExpLock.java:20-28` (trade se neřeší) | Hráč A vymění zamčeného Pokémona s hráčem B. B po bojích nedostává exp, nic mu to nevysvětlí a bez oprávnění zámek nezruší. | Žádná, jde o záměr |
| LOCK-003 | Nízká | `ExpLock.java:35` | Datapack nebo mód v eventu nastaví záporný exp. ExpLock ho zruší i u Pokémona bez zámku. | Neměnit event, když není co omezit |
| LOCK-004 | Nízká | `README.md:10-17` | Hráč se nedozví o stropu ani o `/explockstatus`, admin o uzlu `explock.status`. Nikde není, že `/explock <slot>` u Pokémona se stropem strop zruší, místo aby ho zamkl. | Doplnit README |
| LOCK-005 | Nízká | `fabric.mod.json:11-14` | Odkazy vedou na Fabric a ukázkový mód. Uvedena je licence CC0-1.0, soubor `LICENSE` je MIT. | Opravit metadata |

## 4. Navržené opravy

Změny v Javě jsem přeložil na kopii mimo projekt. V harnessu vyšel strop stejně jako předtím a LOCK-003 fungovalo. Oprávnění spuštěná nebyla.

**LOCK-001**, `ExpLockCommands.java`
```diff
-                .requires(Permissions.require("explock.toggle", 2))
+                .requires(Permissions.require("explock.toggle", 0))
...
-                .requires(Permissions.require("explock.status", 2))
+                .requires(Permissions.require("explock.status", 0))
```
**LOCK-002**: bez opravy, zámek má po trade zůstat.

**LOCK-003**, `ExpLock.java`
```diff
-        int allowed = ExpLockData.allowedExperience(event.getPokemon(), event.getExperience());
+        int requested = event.getExperience();
+        int allowed = ExpLockData.allowedExperience(event.getPokemon(), requested);
+        if (allowed == requested) {
+            return;
+        }
         if (allowed <= 0) {
             event.cancel();
-        } else if (allowed < event.getExperience()) {
+        } else {
             event.setExperience(allowed);
         }
```
Plně zamčený Pokémon zůstane chráněný i před záporným exp.

**LOCK-004**, `README.md` (text předpokládá opravu LOCK-001)
```diff
-There is only one command: `/explock <partyslot>`
-
-Example: locking my first pokémon exp gain will be `/explock 1`
+- `/explock <slot>`: locks exp gain. If the pokémon already has a lock or a level cap, removes it.
+- `/explock <slot> <level>`: lets the pokémon gain exp only up to that level.
+- `/explockstatus <slot>`: shows the current state.
+
+A candy that would go over the level cap is still fully consumed.
...
-By default the command can be run by default users.
-This mod supports LuckPerms, and the permission to use it is `explock.toggle`
+By default all players can use the commands. This mod supports LuckPerms:
+- `explock.toggle` for `/explock`
+- `explock.status` for `/explockstatus`
```

**LOCK-005**, `fabric.mod.json`
```diff
-		"homepage": "https://fabricmc.net/",
-		"sources": "https://github.com/FabricMC/fabric-example-mod"
+		"homepage": "https://github.com/Pokeland-cz/cobblemon-explock",
+		"sources": "https://github.com/Pokeland-cz/cobblemon-explock"
 	},
-	"license": "CC0-1.0",
+	"license": "MIT",
```

## 5. Testy

**Unit testy.** Smysl mají jen pro `ExpLockData` a `onExperienceGained`:
1. Strop ve všech šesti skupinách: pod ním, na něm, nad ním.
2. Přechody stavu: odemčeno → zamčeno → odemčeno; strop → `/explock` → odemčeno; zámek → strop.
3. Nulový a záporný exp u odemčeného a zamčeného Pokémona (LOCK-003).
4. Čtení starších dat `{explock:0b, explock_level:50}`, která zapisovala předchozí verze.

`Pokemon` nejde vytvořit bez načtených species, testy by tedy potřebovaly podobný obchvat jako harness. U takto malého módu stačí ruční scénář, dokud se logika stropu nebude měnit.

**Ruční test ve hře** (hráč bez OP, LuckPerms zapnutý):
1. Bez uzlů zadat `/explock 1`. Dnes příkaz neexistuje, po LOCK-001 funguje.
2. Zamknout Pokémona, vyhrát souboj a zkusit Rare Candy. Exp se nezmění a candy zůstane.
3. Nastavit strop o level výš a použít Exp. Candy XL dvakrát. Pokémon skončí přesně na stropu, první candy se spotřebuje, druhá ne.
4. Zamknout Pokémona uprostřed boje a vyhrát. Exp nepřibude.
5. Dát druhého Pokémona Exp. Share, zamknout ho a vyhrát jiným. Exp mu nepřibude.
6. Zamčeného Pokémona přesunout do PC a zpět, odpojit se, restartovat server. `/explockstatus` ukazuje stále LOCKED.
7. Zamčeného Pokémona vyvinout a potom vyměnit. Po evoluci zůstane zamčený, i po trade zůstane zamčený a nový majitel ho odemkne přes `/explock <slot>`.

## 6. Neověřeno a otázky k záměru

**Neověřeno**
- Chování na běžícím serveru, včetně LuckPerms. Závěry o oprávněních vycházejí z knihovny `fabric-permissions-api`.
- Ostatní módy a datapacky na serveru. Obejít strop mohou ty, které mění exp s prioritou LOWEST, mění level v `LEVEL_UP_EVENT` nebo ho nastavují přímo.
- Zámky z verzí pro Cobblemon 1.6 a starší. Ty se ukládaly jinam (kořenový klíč `explock` mimo `PersistentData`) a kód je od commitu `a57dbc6` nečte. Zámky z verzí pro 1.7 a novějších jsou kompatibilní.

**Rozhodnutí (22. 12. 2026)**
1. Příkazy mají používat všichni hráči: LOCK-001 opraveno, výchozí úroveň je `0`.
2. Zámek má po trade zůstat: LOCK-002 uzavřeno jako záměr. Nový majitel ho po opravě LOCK-001 zruší sám přes `/explock <slot>`.
3. Server je nový, stará data z verzí pro Cobblemon 1.6 se neřeší.
4. LOCK-003, LOCK-004 a LOCK-005 schváleny a opraveny. README navíc uvádí, že zámek po trade zůstává.

**Vylepšení, doplněno po auditu**
1. `/explock all` zamkne celou party, a když je už celá zamčená, odemkne ji. Pokémony se stropem vynechá.
2. Po boji přijde jedna zpráva za každého Pokémona, kterému zámek nebo strop omezil exp.
   Potřebuje event `BATTLE_ENDED`, minimální verze Cobblemonu je proto nově 1.8.2.
