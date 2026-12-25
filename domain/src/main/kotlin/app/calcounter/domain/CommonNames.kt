package app.calcounter.domain

object Synonyms {
    private val groups = listOf(
        "yogurt yoghurt yoghourt", "houmous hummus humous humus", "chilli chili chile", "doughnut donut", "mayonnaise mayo", "prawn shrimp", "aubergine eggplant", "courgette zucchini",
        "omelette omelet", "ketchup catsup", "barbecue bbq barbeque", "vegetable veg", "poppadom papadum papadom poppadum", "lasagne lasagna", "pitta pita", "whisky whiskey",
        "potato spud", "wholemeal wholewheat", "gram gm", "dal dahl daal dhal", "chickpea garbanzo", "mangetout snowpea", "banger sausage", "margarine marg", "pasty pastie",
        "mcdonald mcd maccy macca macdonald", "caffe cafe", "doner donner donor", "naan nan", "saag sag", "christmas xmas",
        "chapati chapatti chappati roti", "pancake crepe",
    ).map { it.split(' ') }

    private val canonical = groups.flatMap { group -> group.map { it to group.first() } }.toMap()
    private val others = groups.flatMap { group -> group.map { it to group } }.toMap()

    fun canonical(word: String): String = FoodRanker.singular(word).let { canonical[it] ?: it }

    fun of(word: String): List<String> {
        val singular = FoodRanker.singular(word)
        return (listOfNotNull(word, singular, FoodRanker.pluralSpeltDifferently(singular)) + others[singular].orEmpty()).distinct()
    }
}

/** Someone who types "steak" wants beef, not the tuna steak that matches just as well, and "chips" aren't tortilla chips. */
object CommonNames {
    private val foods = FoodsByName {
        drinks()
        cocktails()
        breadAndBreakfast()
        dairy()
        meatAndFish()
        vegetablesSidesAndSauces()
        fruitSweetsAndSnacks()
        meals()
    }

    private fun FoodsByName.Names.drinks() {
        name("beer", "lager bitter premium-lager stout-guinness ale-strong alcohol-free-lager")
        name("ale, pale ale", "bitter ale-strong")
        name("ipa, craft beer", "ale-strong bitter")
        name("guinness, stout", "stout-guinness")
        name("cider", "cider-dry cider-sweet")
        name("wine", "red-wine white-wine-dry sparkling-white-wine wine-rose-medium")
        name("mulled wine, gluhwein", "mulled-wine")
        name("prosecco, champagne, cava, fizz, babycham", "sparkling-white-wine")
        name("vodka, gin, rum, whisky, brandy, tequila, spirit, bourbon, shot", "spirits-40")
        name("juice, fruit juice", "orange-juice apple-juice pineapple-juice-unsweetened cranberry-fruit-juice-drink tomato-juice")
        name("protein shake, whey shake", "protein-shake protein-shake-made-with-milk protein-shake-made-with-water")
        name("shake", "protein-shake milkshake-thick protein-shake-made-with-milk protein-shake-made-with-water")
        name("protein shake with milk, whey with milk", "protein-shake-made-with-milk")
        name("protein shake with water, whey with water", "protein-shake-made-with-water")
        name("whey, whey protein, protein powder, protein, scoop of protein, vegan protein, casein", "protein-powder")
        name("kefir, kefir milk", "kefir")
        name("milk, cows milk", "milk-semi-skimmed milk-whole milk-skimmed")
        name("coke, cola, pepsi, coca cola", "cola cola-diet")
        name("diet coke, coke zero, diet cola, pepsi max, diet pepsi, coke zero sugar", "cola-diet cola")
        name("water, tap water, still water, sparkling water, mineral water, hot water, boiled water, boiling water, cold water, iced water, ice water", "water")
        name("squash, cordial", "squash-no-added-sugar squash butternut-squash")
        name("smoothie", "smoothie-fruit")
        name("red bull, redbull, monster", "energy-drink")
        name("bitter", "bitter")
        name("rose, rose wine", "wine-rose-medium")
        name("sherry, dry sherry, sweet sherry, cream sherry", "sherry-medium")
        name("eggnog, egg nog", "eggnog")
        name("shandy", "shandy-50-lager-homemade")
        name("baileys, irish cream", "cream-liqueur-baileys-type")
        name("liqueur, advocaat, amaretto, disaronno, limoncello, kahlua, tia maria, sloe gin, schnapps, peach schnapps, jagermeister", "liqueurs-low-medium-strength")
        name("cointreau, triple sec, grand marnier, drambuie, sambuca", "liqueurs-high-strength")
        name("tonic, tonic water", "tonic-water")
        name("cranberry juice", "cranberry-fruit-juice-drink")
        name("lucozade", "lucozade")
        name("coconut milk, tinned coconut milk", "coconut-milk-retail")
        name("lemon juice", "lemon-juice-fresh")
        name("lime juice", "lime-juice-fresh")
    }

    private fun FoodsByName.Names.cocktails() {
        name("aperol, spritz, aperol spritz", "aperol-spritz")
        name("campari spritz, campari and soda", "campari-spritz")
        name("pornstar martini, porn star martini, passion fruit martini, passionfruit martini", "pornstar-martini")
        name("espresso martini, coffee martini", "espresso-martini")
        name("martini, dry martini, vodka martini, gin martini", "dry-martini espresso-martini")
        name("pimms, pimms and lemonade, pimms cup", "pimm-s-and-lemonade")
        name("mojito", "mojito")
        name("margarita, frozen margarita, spicy margarita", "margarita-cocktail")
        name("daiquiri", "daiquiri strawberry-daiquiri")
        name("strawberry daiquiri, frozen strawberry daiquiri", "strawberry-daiquiri")
        name("pina colada", "pi-a-colada")
        name("cosmopolitan, cosmo", "cosmopolitan")
        name("sex on the beach", "sex-on-the-beach")
        name("long island iced tea, long island ice tea, long island", "long-island-iced-tea")
        name("mimosa, bucks fizz", "buck-s-fizz")
        name("bellini, peach bellini", "bellini")
        name("spritzer, wine spritzer, white wine spritzer", "white-wine-spritzer")
        name("whisky sour, bourbon sour", "whisky-sour")
        name("amaretto sour, disaronno sour", "amaretto-sour")
        name("jagerbomb, jager bomb", "j-gerbomb")
        name("dark and stormy, dark n stormy", "dark-and-stormy")
        name("snowball cocktail, advocaat and lemonade", "snowball-advocaat-cocktail")
    }

    private fun FoodsByName.Names.breadAndBreakfast() {
        name("bread, slice of bread", "white-bread-sliced wholemeal-bread-sliced seeded-bread brown-bread")
        name("white bread", "white-bread-sliced")
        name("wholemeal bread", "wholemeal-bread-sliced")
        name("toast", "white-bread-sliced wholemeal-bread-sliced brown-bread")
        name("roll, bread roll, bap, barm, cob, burger bun, bun", "white-roll-soft")
        name("wrap, tortilla", "tortilla-wrap")
        name("ciabatta loaf, ciabatta bread", "ciabatta")
        name("puff pastry, puff pastry sheet, ready rolled puff pastry", "pastry-flaky-puff-retail")
        name("shortcrust pastry, ready rolled shortcrust pastry", "pastry-shortcrust-retail")
        name("filo, filo pastry, phyllo, phyllo dough", "pastry-filo-retail")
        name("sourdough, sourdough toast", "sourdough-bread")
        name("brioche, brioche roll", "brioche-bun")
        name("fruit loaf, fruit bread, fruited loaf, raisin bread, raisin loaf, currant bread, fruit toast, raisin toast", "fruit-loaf")
        name("cereal", "cornflakes wheat-biscuits-weetabix-type granola muesli bran-flakes")
        name("weetabix, weet a bix, weetbix", "wheat-biscuits-weetabix-type")
        name("porridge, oats, oatmeal", "porridge-oats")
        name("spread, margarine, flora", "reduced-fat-spread butter-spreadable")
        name("jam", "jam")
        name("marmalade", "marmalade")
        name("golden syrup, syrup", "syrup-golden")
        name("lemon curd", "lemon-curd")
        name("nutella, chocolate spread, hazelnut spread", "chocolate-hazelnut-spread-nutella-type")
        name("pitta, pitta bread, white pitta", "pitta-bread-white")
        name("breadcrumb, breadcrumbs", "white-bread-sliced")
        name("breadstick", "breadsticks-plain")
        name("cracker", "cream-crackers oatcakes")
        name("crispbread, ryvita", "crispbread-rye")
        name("frosties, frosted flakes", "frosted-flakes-frosties-type")
        name("coco pops, cocopops", "chocolate-crisped-rice-coco-pops-type")
        name("rice krispies", "crisped-rice-rice-krispies-type")
        name("special k", "malted-flakes-special-k-type")
        name("shreddies", "malted-wheat-shreddies-type")
        name("cheerios", "multigrain-hoops-cheerios-type")
        name("pancake, sweet pancake, thin pancake, english pancake, french pancake", "pancake-sweet scotch-pancakes")
        name("teacake, tea cake, toasted teacake, toasted tea cake, fruit teacake, fruited teacake, currant teacake", "teacake")
        name("potato scone, tattie scone, tatty scone, potato farl, potato bread, fried potato bread", "potato-scone")
        name("soda bread, soda farl, wheaten bread", "soda-bread")
        name("chapati, phulka", "chapatis-made-with-fat-retail chapatis-made-without-fat")
        name("paratha, plain paratha", "paratha")
        name("dosa, plain dosa", "dosa-plain masala-dosa")
        name("masala dosa, potato dosa", "masala-dosa")
        name("spaghetti hoop, hoop, spaghetti ring, tinned spaghetti, alphabetti, alphabetti spaghetti, spaghetti letter", "pasta-spaghetti-canned-in-tomato-sauce")
        name("marmite, vegemite, yeast extract", "yeast-extract")
        name("maple syrup", "maple-syrup")
        name("smoked salmon bagel, salmon bagel, smoked salmon and cream cheese bagel, salmon and cream cheese bagel, cream cheese and smoked salmon bagel, cream cheese and salmon bagel, smoked salmon cream cheese bagel, salmon cream cheese bagel", "smoked-salmon-and-cream-cheese-bagel")
        name("bacon bagel", "bacon-bagel")
        name("ham and cheese bagel, cheese and ham bagel", "ham-and-cheese-bagel")
    }

    private fun FoodsByName.Names.dairy() {
        name("cheese", "cheddar-cheese mozzarella feta soft-cheese-full-fat halloumi parmesan brie cheese-red-leicester cottage-cheese")
        name("cheddar, cathedral city, cathedral city cheddar, pilgrims choice, grated cheese, grated cheddar, sliced cheese, sliced cheddar", "cheddar-cheese cheddar-reduced-fat")
        name("cream cheese, philadelphia, soft cheese", "soft-cheese-full-fat soft-cheese-light")
        name("cream", "double-cream single-cream")
        name("yogurt, plain yogurt, natural yogurt", "natural-yogurt-whole-milk greek-yogurt natural-yogurt-low-fat fruit-yogurt-low-fat skyr protein-yogurt")
        name("skyr, icelandic yogurt", "skyr skyr-with-fruit")
        name("protein yogurt, high protein yogurt", "protein-yogurt skyr")
        name("greek yogurt", "greek-yogurt")
        name("butter", "butter butter-spreadable")
        name("ghee", "ghee-butter")
        name("lard", "lard")
        name("whipping cream, whipped cream", "cream-fresh-whipping")
        name("stilton, blue cheese", "cheese-stilton-blue")
        name("goats cheese, goat cheese", "cheese-goats-milk-full-fat-soft-white-rind")
        name("paneer", "cheese-paneer")
        name("camembert", "cheese-camembert")
        name("magnum", "chocolate-ice-cream-bar-magnum-type")
        name("cornetto", "cornetto-type-ice-cream-cone")
        name("ice cream cone, ice cream cornet, soft scoop ice cream cone, soft serve, soft serve cone, whippy, mr whippy, mr whippy cone, whippy ice cream", "ice-cream-cone-soft-serve")
        name("flake cone, 99 flake", "ice-cream-cone-with-a-flake")
        name("ice cream", "vanilla-ice-cream chocolate-ice-cream-luxury")
    }

    private fun FoodsByName.Names.meatAndFish() {
        name("chicken", "chicken-breast-skinless chicken-thighs-skinless roast-chicken-meat-only breaded-chicken")
        name("chicken breast", "chicken-breast-skinless chicken-breast-with-skin")
        name("chicken thigh", "chicken-thighs-skinless")
        name("roast chicken", "roast-chicken-meat-only whole-roast-chicken-with-skin")
        name("nugget, chicken nugget, goujon, chicken goujon, chicken strip, chicken tender, chicken dipper", "breaded-chicken")
        name("beef", "roast-beef-topside-lean beef-mince-lean-5-fat rump-steak-lean stewing-beef-lean")
        name("roast beef", "roast-beef-topside-lean")
        name("steak, beef steak", "sirloin-steak-lean rump-steak-lean fillet-steak-lean")
        name("mince, beef mince, minced beef, ground beef", "beef-mince-12-fat beef-mince-lean-5-fat beef-mince-standard")
        name("chicken thigh with skin, skin-on chicken thigh, skin-on chicken thigh fillet", "chicken-thighs-with-skin")
        name("chicken breast with skin, skin-on chicken breast, skin-on chicken breast fillet", "chicken-breast-with-skin chicken-breast-skinless")
        name("roast chicken with skin, skin-on roast chicken, skin-on roasted chicken", "whole-roast-chicken-with-skin")
        name("chicken leg, fried chicken leg, chicken quarter, chicken leg quarter", "chicken-leg-quarter-meat-and-skin")
        name("chipolata, pork chipolata", "pork-sausages")
        name("burger, beef burger in a bun, homemade burger, pub burger, gourmet burger", "burger-beef-with-bun-homemade cheeseburger-homemade-or-pub cheeseburger-takeaway beef-burger")
        name("beefburger, burger patty, beef patty", "beef-burger burger-beef-with-bun-homemade")
        name("cheeseburger, cheese burger, smash burger, smashburger", "cheeseburger-homemade-or-pub cheeseburger-takeaway")
        name("bacon cheeseburger, bacon burger, cheese and bacon burger, bacon and cheese burger", "bacon-cheeseburger")
        name("veggie burger, vegetable burger, vegetarian burger, bean burger, vegan burger", "veggie-burger-in-a-bun vegetable-burger")
        name("pork", "pork-loin-steak-lean roast-pork-leg pork-fillet pork-belly")
        name("pork chop", "pork-loin-steak-lean")
        name("roast pork", "roast-pork-leg")
        name("lamb", "roast-lamb-leg lamb-chops-loin lamb-mince")
        name("lamb chop", "lamb-chops-loin")
        name("roast lamb", "roast-lamb-leg")
        name("turkey, roast turkey", "turkey-breast")
        name("bacon", "back-bacon streaky-bacon back-bacon-fat-trimmed")
        name("sausage", "pork-sausages pork-sausages-reduced-fat vegetarian-sausages")
        name("fish, white fish", "cod-fillet haddock-fillet salmon-fillet fish-fingers tuna-in-brine-drained mackerel-fillet")
        name("cod", "cod-fillet cod-in-batter-chip-shop breaded-cod-baked")
        name("haddock", "haddock-fillet")
        name("salmon", "salmon-fillet smoked-salmon")
        name("chip shop chip", "chips-chip-shop")
        name("battered fish, chip shop fish, fish in batter, battered cod", "cod-in-batter-chip-shop")
        name("sardine, tinned sardine, sardine in oil, sardine in sunflower oil", "sardines-canned-in-sunflower-oil-drained")
        name("cold cut, cold meat, sliced ham, ham slice", "ham")
        name("garlic baguette, garlic ciabatta, garlic bread slice", "garlic-bread")
        name("tuna, tinned tuna, canned tuna, tuna in brine, tuna in spring water, tuna in water", "tuna-in-brine-drained tuna-in-oil-drained tuna-steak")
        name("prawn", "king-prawns prawns-small-cooked")
        name("egg", "egg")
        name("scotch egg", "scotch-eggs-retail")
        name("pickled egg", "pickled-egg")
        name("faggot, faggot in gravy, faggot and gravy", "faggots-in-gravy-retail")
        name("roast gammon, baked gammon, roast ham, baked ham", "gammon")
        name("gammon steak, gammon joint", "gammon")
        name("turkey steak, turkey breast steak, turkey escalope, turkey fillet", "turkey-breast")
        name("duck breast, duck breast fillet", "duck-breast-with-skin")
        name("duck leg", "duck-leg-with-skin")
        name("venison, venison steak", "venison-meat-only venison")
        name("beef joint, roasting joint, beef roasting joint", "roast-beef-topside-lean")
        name("sea bass", "sea-bass-fillet")
        name("sea bream, bream", "bream-sea")
        name("trout, trout fillet, rainbow trout", "trout-rainbow-flesh-only trout-brown")
        name("monkfish", "monkfish-flesh-only")
        name("hake, hake fillet", "hake-flesh-only")
        name("scallop, king scallop", "scallops")
        name("squid", "squid")
        name("turkey mince, minced turkey", "turkey-mince")
        name("venison", "venison-meat-only")
        name("duck, roast duck", "duck-meat-only duck-meat-fat-and-skin crispy-duck")
        name("haggis", "haggis")
        name("spam, luncheon meat", "luncheon-meat-chinese")
        name("liver", "liver-lamb liver-calf liver-chicken liver-pig")
        name("frankfurter", "frankfurter")
        name("hot dog, hotdog", "frankfurter-with-bun")
        name("kipper", "kippers-flesh-only")
        name("plaice", "plaice-flesh-only plaice-in-breadcrumbs")
        name("mussel", "mussels-purchased-cooked mussels-in-white-wine-sauce")
        name("meatball", "meatballs-pork-and-beef-in-tomato-sauce-homemade")
        name("scampi", "scampi-coated-in-breadcrumbs")
    }

    private fun FoodsByName.Names.vegetablesSidesAndSauces() {
        name("sun dried tomato, sundried tomato", "sundried-tomatoes")
        name("celeriac", "celeriac")
        name("spring green", "spring-greens")
        name("cauliflower rice", "cauliflower")
        name("turnip", "turnip turnip-flesh-only")
        name("plantain", "plantain-ripe plantain-flesh-only plantain-green-flesh")
        name("corn cob", "corn-on-the-cob")
        name("bean", "baked-beans kidney-beans green-beans")
        name("chip", "oven-chips chips-chip-shop fries-fast-food")
        name("fry, french fry", "fries-fast-food oven-chips")
        name("wedge, potato wedge", "potato-wedges")
        name("potato", "potatoes-white new-potatoes jacket-potato mashed-potato")
        name("baked potato", "jacket-potato")
        name("mash", "mashed-potato")
        name("pea", "peas-frozen peas-fresh mushy-peas")
        name("pepper", "red-pepper yellow-pepper green-pepper black-pepper")
        name("chilli", "chilli-con-carne red-chilli chilli-sauce")
        name("bean chilli, vegetable chilli, veggie chilli, vegetarian chilli, vegan chilli, lentil chilli, bean and lentil chilli", "chilli-bean-and-lentil-homemade chilli-vegetable-homemade")
        name("quorn chilli, quorn mince chilli", "chilli-quorn-homemade")
        name("red onion, white onion, brown onion, yellow onion", "onions")
        name("white cabbage, green cabbage, savoy cabbage", "cabbage")
        name("lettuce, green lettuce, iceberg lettuce, romaine lettuce, little gem, little gem lettuce", "lettuce")
        name("red tomato, ripe tomato, salad tomato, vine tomato, beef tomato", "tomatoes")
        name("olive, black olive, green olive", "olives-green")
        name("salad, side salad, green salad", "mixed-side-salad-no-dressing")
        name("sprout", "brussels-sprouts")
        name("frozen vegetable, frozen mixed vegetable, steamed vegetable, boiled vegetable, steamed mixed vegetable", "vegetables-mixed-frozen")
        name("edamame, edamame bean", "beans-edamame-frozen")
        name("vegetable, mixed vegetable, stir fry vegetable, stir fried vegetable", "vegetables-mixed-stir-fry-type-frozen vegetables-takeaway")
        name("sweetcorn, corn", "sweetcorn-canned corn-on-the-cob")
        name("rice", "white-rice-basmati white-rice-long-grain brown-rice")
        name("white rice", "white-rice-basmati white-rice-long-grain")
        name("pasta", "white-pasta spaghetti wholewheat-pasta")
        name("noodle", "egg-noodles rice-noodles")
        name("tortellini, ravioli, filled pasta, tortelloni", "pasta-egg-fresh-filled-with-cheese-only pasta-egg-fresh-filled-with-meat")
        name("oil, cooking oil", "olive-oil vegetable-oil sunflower-oil")
        name("mayonnaise", "mayonnaise mayonnaise-reduced-fat")
        name("ketchup, tomato sauce, red sauce", "tomato-ketchup")
        name("pasta sauce, tomato pasta sauce", "tomato-pasta-sauce")
        name("soup", "tomato-soup-cream-of vegetable-soup chicken-soup-cream-of")
        name("tomato soup", "tomato-soup-cream-of tomato-soup-fresh")
        name("broad bean", "beans-broad-whole")
        name("runner bean", "beans-runner")
        name("pumpkin", "pumpkin-flesh-only")
        name("swede, neep", "swede-flesh-only")
        name("kale, curly kale", "curly-kale")
        name("spring onion", "spring-onions-bulbs-and-tops")
        name("radish", "radish-red-flesh-and-skin")
        name("bulgur, bulgur wheat, bulgar wheat", "wheat-bulgur")
        name("polenta", "polenta-hydrated")
        name("macaroni", "white-pasta")
        name("basmati, basmati rice", "white-rice-basmati")
        name("egg fried rice, fried rice", "egg-fried-rice-takeaway")
        name("cauliflower cheese", "cauliflower-cheese-retail")
        name("potato salad", "salad-potato-with-mayonnaise-retail")
        name("greek salad, feta salad, greek feta salad", "salad-greek")
        name("potato croquette, croquette", "potato-croquettes")
        name("bubble and squeak", "bubble-and-squeak-homemade")
        name("ratatouille", "ratatouille-homemade")
        name("saag", "saag-homemade")
        name("saag aloo, aloo saag, aloo palak", "bhaji-spinach-and-potato-homemade")
        name("bombay potato, bombay aloo, aloo", "curry-bombay-potato-homemade")
        name("aloo gobi, aloo gobhi", "bhaji-cauliflower-and-potato-homemade")
        name("stuffing, stuffing ball, sage and onion stuffing, sage and onion stuffing ball", "stuffing-sage-and-onion-homemade stuffing")
        name("braised red cabbage, spiced red cabbage, red cabbage with apple", "cabbage-red")
        name("chutney", "chutney-mango-sweet")
        name("pickle, sweet pickle, branston, branston pickle, ploughmans pickle", "pickle-sweet")
        name("pickled onion, silverskin onion, silverskin", "onions-pickled-drained")
        name("carrot stick, carrot baton", "carrots")
        name("carrot and swede, swede and carrot, swede and carrot mash", "carrot-and-swede-mash")
        name("onion bhaji, bhaji", "pakora-bhajia-onion-homemade")
        name("samosa", "vegetable-samosa meat-samosas-takeaway")
        name("meat samosa, lamb samosa", "meat-samosas-takeaway")
        name("raita", "raita-homemade")
        name("hollandaise, hollandaise sauce", "hollandaise-sauce-homemade")
        name("sauce", "tomato-ketchup brown-sauce mayonnaise barbecue-sauce chilli-sauce tomato-pasta-sauce soy-sauce")
        name("cheese sauce", "cheese-sauce-made-with-semi-skimmed-milk-homemade")
        name("white sauce, bechamel", "white-sauce-savoury-made-with-semi-skimmed-milk-homemade")
        name("bread sauce", "bread-sauce-made-with-semi-skimmed-milk-homemade")
        name("carbonara sauce", "sauce-pasta-carbonara-type")
        name("french dressing, vinaigrette, salad dressing", "dressing-french")
        name("taramasalata", "taramasalata")
        name("sesame oil", "oil-sesame")
        name("tomato puree", "tomato-puree")
        name("potato smile, smile, smiley face, potato smiley, potato smiley face, potato letter, alphabite, potato alphabet, potato shape", "potato-products-shaped-frozen")
        name("roast vegetable, roasted vegetable, mediterranean vegetable, roast mediterranean vegetable, roasted mediterranean vegetable, grilled vegetable, griddled vegetable", "roasted-vegetables")
        name("caribbean rice and pea, jamaican rice and pea, coconut rice and pea", "rice-and-red-kidney-beans")
        name("champ mash, colcannon", "mashed-potato")
        name("sweetcorn fritter, corn fritter", "corn-fritters-homemade")
        name("apple sauce", "apple-sauce-homemade")
    }

    private fun FoodsByName.Names.fruitSweetsAndSnacks() {
        name("stewed apple", "apples-cooking-flesh-only")
        name("red apple, green apple, granny smith, granny smith apple, gala apple, pink lady, pink lady apple, braeburn, braeburn apple, eating apple", "apple")
        name("grape, red grape, black grape, purple grape, seedless grape", "grapes-red grapes-green")
        name("green grape, white grape", "grapes-green grapes-red")
        name("green pear, conference pear", "pear")
        name("ripe banana, green banana, yellow banana", "banana")
        name("red plum, purple plum", "plum")
        name("green kiwi, golden kiwi, kiwi fruit", "kiwi")
        name("berry", "strawberries blueberries raspberries blackberries")
        name("seed, mixed seed", "sunflower-seeds pumpkin-seeds sesame-seeds")
        name("protein bar, high protein bar", "protein-bar protein-flapjack")
        name("nakd bar, nakd, fruit and nut bar, date bar", "fruit-and-nut-bar")
        name("energy ball, protein ball", "protein-ball")
        name("breakfast biscuit", "breakfast-biscuit")
        name("jerky, beef jerky", "beef-jerky biltong")
        name("lentil crisp, lentil chip", "lentil-crisps")
        name("vegetable crisp, veg crisp, veggie crisp, veggie straw", "vegetable-crisps")
        name("nut", "mixed-nuts almonds cashew-nuts peanuts-roasted-and-salted walnuts pistachio-nuts-kernel-only")
        name("peanut", "peanuts-roasted-and-salted peanuts-plain")
        name("crisp", "potato-crisps tortilla-chips lentil-crisps vegetable-crisps")
        name("popcorn", "popcorn-salted popcorn-sweet")
        name("chocolate biscuit", "chocolate-digestive biscuits-fully-coated-with-chocolate chocolate-wafer-biscuit-kit-kat-type chocolate-chip-cookies")
        name("biscuit", "digestive-biscuits chocolate-digestive rich-tea-biscuits shortbread jam-sandwich-biscuits oat-biscuits ginger-nuts chocolate-chip-cookies")
        name("digestive", "digestive-biscuits chocolate-digestive")
        name("lemon drizzle, lemon drizzle cake, lemon cake", "lemon-drizzle-cake")
        name("cookie, chocolate chip cookie, choc chip cookie", "biscuits-cookies-chocolate-chip-american-style chocolate-chip-cookies")
        name("muffin", "blueberry-muffin chocolate-muffin english-muffin")
        name("rice cake", "rice-cakes")
        name("twix", "chocolate-covered-caramel-and-biscuit-fingers")
        name("cake, birthday cake", "victoria-sponge chocolate-cake carrot-cake fruit-cake")
        name("chocolate, chocolate bar", "milk-chocolate dark-chocolate white-chocolate")
        name("brownie", "chocolate-brownie")
        name("french fancy, fondant fancy", "french-fancy")
        name("almond slice", "almond-slice")
        name("angel slice, lemon slice, country slice", "angel-slice")
        name("angel cake", "angel-cake")
        name("battenberg, battenburg, battenberg cake, battenburg cake", "battenberg")
        name("viennese whirl", "viennese-whirl")
        name("mini roll, chocolate mini roll", "chocolate-mini-roll")
        name("millionaires shortbread, caramel shortbread, caramel slice, caramel square", "millionaire-s-shortbread")
        name("rocky road", "rocky-road")
        name("custard slice, vanilla slice", "custard-slice")
        name("doughnut", "doughnut-jam doughnut-ring-iced")
        name("ring doughnut, glazed doughnut, iced doughnut, sugar doughnut, krispy kreme, krispy kreme doughnut, original glazed doughnut", "doughnut-ring-iced")
        name("sugar", "white-sugar brown-sugar")
        name("lemon", "lemons-peeled-flesh-only")
        name("lime", "limes-flesh-only")
        name("cherry", "cherries-flesh-and-skin")
        name("nectarine", "nectarines-flesh-and-skin")
        name("apricot, fresh apricot", "apricots-flesh-and-skin apricots-ready-to-eat-semi-dried")
        name("dried apricot", "apricots-ready-to-eat-semi-dried")
        name("fig, fresh fig", "figs-whole-green-fruit")
        name("prune", "prunes-ready-to-eat-semi-dried")
        name("pomegranate, pomegranate seed", "pomegranate-flesh-and-pips")
        name("passion fruit, passionfruit", "passion-fruit-flesh-and-pips")
        name("fruit salad, fruit, fresh fruit, mixed fruit, fruit bowl, fruit pot, fruit cup", "fruit-salad-homemade")
        name("pistachio, pistachio nut", "pistachio-nuts-kernel-only")
        name("tangerine, clementine, mandarin, easy peeler", "satsuma-or-clementine")
        name("fudge", "fudge-homemade")
        name("brazil nut", "brazil-nuts-kernel-only")
        name("pecan, pecan nut", "pecan-nuts-kernel-only")
        name("hazelnut", "hazelnuts-kernel-only")
        name("cocoa, cocoa powder", "cocoa-powder")
        name("desiccated coconut", "coconut-desiccated")
        name("jaffa cake", "jaffa-cakes")
        name("fig roll", "fig-rolls")
        name("jelly", "jelly-made-with-water")
        name("meringue", "meringue-homemade")
        name("pavlova", "pavlova-with-fruit-and-cream")
        name("jam tart", "jam-tarts-retail")
        name("bakewell, bakewell tart, cherry bakewell", "tarts-bakewell-iced-retail")
        name("chocolate log, chocolate yule log", "yule-log")
        name("advent chocolate, advent calendar, chocolate from advent calendar", "advent-calendar-chocolate")
        name("cheese straw, cheese twist", "cheese-straws-twists-retail")
        name("treacle tart", "treacle-tart-homemade")
        name("bread pudding", "bread-pudding-homemade")
        name("bread and butter pudding", "pudding-bread-and-butter-homemade")
        name("spotted dick", "pudding-spotted-dick-homemade")
        name("trifle", "trifle")
        name("waffle", "waffle")
        name("kit kat, kitkat", "chocolate-wafer-biscuit-kit-kat-type")
        name("maltesers, malteser", "maltesers-and-similar-products")
        name("bounty, bounty bar", "bounty-bar-and-own-brand-equivalents")
        name("snickers, snickers bar", "topic-snickers-and-own-brand-equivalents")
        name("milky way", "milky-way-and-own-brand-equivalents")
        name("creme egg", "creme-egg")
        name("bueno, kinder bueno, kinder bueno bar", "chocolate-hazelnut-wafer-bar-kinder-bueno-type")
        name("kinder egg, kinder surprise, kinder surprise egg", "chocolate-egg-with-a-toy-kinder-surprise-type")
        name("ice lolly, lolly, ice pop, fruit lolly, fruit ice lolly, rocket lolly", "lollies-with-real-fruit-juice lollies-containing-ice-cream")
        name("fab, fab lolly, twister lolly, twister ice lolly, milk lolly, ice cream lolly", "lollies-containing-ice-cream")
        name("eton mess", "eton-mess")
        name("custard tart, egg custard tart, egg custard, pastel de nata, portuguese custard tart, egg tart", "custard-tart")
        name("sundae, ice cream sundae, knickerbocker glory", "knickerbocker-glory-homemade chocolate-nut-sundae")
        name("chocolate sundae, chocolate fudge sundae, hot fudge sundae", "chocolate-nut-sundae")
        name("eve pudding", "pudding-eve-s-pudding-homemade")
        name("smarties, smartie", "smartie-type-sweets")
        name("mint, polo mint", "peppermints")
        name("wine gum, fruit gum, jelly baby", "fruit-gums-jellies")
        name("fruit pastille", "fruit-pastilles")
    }

    private fun FoodsByName.Names.meals() {
        name("pizza", "pizza-cheese-and-tomato pizza-pepperoni-or-meat pizza-vegetable")
        name("kfc twister, twister wrap, kfc twister wrap", "${Food.MENU}kfc-kentucky-mayo-twister")
        name("big mac", "${Food.MENU}mcdonalds-big-mac big-mac")
        name("whopper", "${Food.MENU}burger-king-whopper burger-whopper-takeaway")
        name("half chicken, half nandos chicken, nandos half chicken, half chicken nandos", "${Food.MENU}nandos-half-chicken")
        name("quarter chicken, quarter nandos chicken, nandos quarter chicken, quarter chicken nandos", "${Food.MENU}nandos-quarter-chicken")
        name("mcnugget, chicken mcnugget, mcdonalds nugget, mcdonalds chicken nugget, mcdonalds mcnugget", "${Food.MENU}mcdonalds-chicken-mcnuggets")
        name("mcdonalds fries, mcdonalds chips", "${Food.MENU}mcdonalds-fries")
        name("burger king fries, burger king chips", "${Food.MENU}burger-king-regular-fries")
        name("kfc fries, kfc chips", "${Food.MENU}kfc-fries")
        name("leon fries", "${Food.MENU}leon-baked-fries")
        for ((chain, croissant) in listOf("pret" to "pret-all-butter", "costa" to "costa-all-butter", "greggs" to "greggs-all-butter", "starbucks" to "starbucks-butter", "nero" to "caffe-nero-butter", "leon" to "leon-organic-butter")) {
            name("$chain croissant, $chain butter croissant, $chain plain croissant", "${Food.MENU}$croissant-croissant")
        }
        name("wagamama chicken ramen", "${Food.MENU}wagamama-grilled-chicken-ramen")
        name("kfc chicken, kfc original recipe chicken, original recipe chicken, piece of kfc chicken", "${Food.MENU}kfc-original-recipe-chicken-thigh ${Food.MENU}kfc-original-recipe-chicken-drumstick")
        name("stew, beef stew, casserole, beef casserole", "stew-beef-homemade")
        name("irish stew, lamb stew, cawl, scouse, lobscouse", "stew-irish-homemade")
        name("scotch broth", "scotch-broth-homemade")
        name("steak and kidney pudding", "steak-and-kidney-pudding-homemade")
        name("coronation chicken", "coronation-chicken-homemade")
        name("banana bread, banana loaf", "banana-bread-homemade")
        name("gingerbread", "gingerbread-homemade")
        name("macaroon", "macaroon-homemade")
        name("welsh cake", "welsh-cakes-homemade")
        name("brandy snap", "brandy-snaps-homemade")
        for (filling in listOf("chicken", "beef", "pork", "steak", "lamb", "carnitas", "barbacoa")) {
            name("$filling burrito", "burrito bean-burrito")
            name("$filling burrito bowl", "burrito-bowl")
            name("$filling taco", "taco fish-taco")
            name("$filling quesadilla", "quesadilla")
            name("$filling ramen", "ramen")
            name("$filling pho", "pho")
        }
        name("burrito", "burrito bean-burrito")
        name("vegetable burrito, veggie burrito", "bean-burrito")
        name("burrito bowl", "burrito-bowl")
        name("fish taco, prawn taco", "fish-taco taco")
        name("cheese quesadilla", "quesadilla")
        name("fajita, chicken fajita, fajita wrap, chicken fajita wrap, beef fajita", "fajita-chicken-in-a-wrap")
        name("nachos, nachos with cheese, cheesy nachos, loaded nachos, nachos with salsa and guacamole", "nachos-with-cheese")
        name("cheesy chips, chips and cheese, chips with cheese, cheesy fries, cheese fries", "chips-with-cheese loaded-fries")
        name("loaded fries, loaded chips, dirty fries", "loaded-fries")
        name("gyros, chicken gyros, pork gyros, lamb gyros, souvlaki wrap, shawarma, chicken shawarma, lamb shawarma, shawarma wrap", "gyros-in-flatbread")
        name("pad thai, chicken pad thai, prawn pad thai", "pad-thai")
        name("kung po chicken, kung pao chicken", "kung-pao-chicken")
        name("crispy chilli beef, crispy chilli chicken, chilli beef, sticky chilli beef", "crispy-chilli-chicken-or-beef")
        name("vinegar, malt vinegar", "vinegar")
        name("salt and pepper chicken, salt and chilli chicken, salt and pepper chicken wings", "salt-and-pepper-chicken")
        name("salt and pepper chips, salt and chilli chips", "salt-and-pepper-chips")
        name("hot and sour soup, tom yum, tom yum soup", "hot-and-sour-soup")
        name("california roll, sushi roll, avocado roll, cucumber roll, maki, maki roll", "sushi-roll-vegetable-or-california sushi-roll-salmon-or-tuna")
        name("salmon roll, tuna roll, spicy tuna roll, salmon maki, tuna maki", "sushi-roll-salmon-or-tuna")
        name("bao, bao bun, pork bao, pork bao bun, chicken bao, chicken bao bun", "bao-bun-filled")
        name("gyoza, chicken gyoza, pork gyoza, prawn gyoza, vegetable gyoza, potsticker, fried dumpling", "gyoza")
        name("seafood paella, chicken paella", "paella")
        name("katsu, chicken katsu, katsu curry, chicken katsu curry", "chicken-katsu-curry")
        name("caesar salad, chicken caesar salad", "chicken-caesar-salad")
        name("eggs royale, eggs benedict, eggs florentine, egg benedict, egg royale", "eggs-benedict")
        name("avocado toast, avocado on toast, smashed avocado, smashed avocado on toast, avo toast, avo on toast", "avocado-on-toast")
        name("fish finger sandwich, fish finger butty", "fish-finger-sandwich")
        name("battered sausage, sausage in batter, chip shop sausage", "battered-sausage")
        name("thai curry, thai green curry, green thai curry, thai green chicken curry", "thai-green-curry-chicken")
        name("thai red curry, red thai curry, thai red chicken curry, massaman curry, panang curry, thai yellow curry", "thai-red-curry-chicken")
        name("curry, chicken curry, turkey curry", "chicken-curry chicken-tikka-masala chicken-korma vegetable-curry")
        name("tikka masala", "chicken-tikka-masala")
        name("korma", "chicken-korma")
        name("curry goat, goat curry, curried goat, mutton curry, curry mutton, curried mutton", "curry-goat")
        name("jerk chicken, jerk chicken leg, jerk chicken thigh", "jerk-chicken")
        name("rogan josh", "lamb-rogan-josh")
        name("vindaloo", "curry-chicken-vindaloo-homemade")
        name("pasanda", "chicken-pasanda")
        for (style in listOf("jalfrezi", "madras", "balti", "bhuna", "dopiaza", "dhansak")) {
            name(style, "chicken-$style")
            name("lamb $style", "lamb-curry")
            name("beef $style", "beef-curry")
            name("prawn $style, king prawn $style", "prawn-curry")
            name("vegetable $style", "vegetable-curry")
        }
        name("prawn bhuna, king prawn bhuna", "curry-prawn-bhuna-takeaway")
        name("prawn madras, king prawn madras", "curry-prawn-madras-takeaway")
        name("lamb vindaloo", "curry-lamb-vindaloo-homemade")
        name("beef vindaloo", "beef-curry")
        name("chicken tikka, tandoori chicken, chicken tandoori, tandoori", "curry-chicken-tandoori-retail")
        name("tarka dal, tadka dal, dal makhani, dal curry, chana dal, moong dal, toor dal, masoor dal, lentil dal, lentil curry", "dal")
        name("chana masala, chana, chole, chickpea curry", "curry-chick-pea-whole-and-tomato-punjabi-with-vegetable-oil-homemade")
        name("paneer curry, paneer masala, paneer butter masala, shahi paneer, paneer makhani", "paneer-tikka-masala")
        name("palak paneer", "saag-paneer")
        name("sheekh kebab, seekh kebab", "seekh-kebab")
        name("fishcake", "fish-cakes salmon-fish-cakes")
        name("saltfish, salt fish, salt cod, bacalhau, bacalao", "cod-dried-salted")
        name("lychee", "lychees-flesh-only")
        name("rhubarb, stewed rhubarb", "rhubarb-stems-only")
        name("garlic naan, garlic and coriander naan, garlic naan bread", "garlic-naan")
        name("vegan sausage, vegetarian sausage, veggie sausage, plant based sausage, meat free sausage, meatless sausage", "vegetarian-sausages")
        name("spag bol, spaghetti bolognese, spaghetti bolognaise", "spaghetti-bolognese")
        name("quiche", "quiche-lorraine vegetable-quiche")
        name("mac and cheese, mac n cheese", "macaroni-cheese")
        name("chow mein, special chow mein, prawn chow mein", "chicken-chow-mein")
        name("special fried rice, house special fried rice, yung chow fried rice", "special-fried-rice")
        name("chicken ball, battered chicken ball, chinese chicken ball", "chicken-balls-battered")
        name("satay, satay chicken, chicken satay skewer", "chicken-satay-takeaway")
        name("black bean beef, beef and black bean sauce, beef black bean", "beef-in-black-bean-sauce")
        name("black bean chicken, chicken and black bean sauce, chicken black bean", "chicken-stir-fried-with-peppers-in-black-bean-sauce-homemade")
        name("chinese curry, chinese chicken curry", "chinese-chicken-curry")
        name("singapore noodle, singapore fried noodle, singapore vermicelli, singapore fried rice noodle", "singapore-noodles")
        name("egg fu yung, foo yung, chicken foo yung, egg foo yung", "egg-foo-yung")
        name("duck pancake, crispy duck pancake, peking duck pancake, hoisin duck pancake, crispy duck and pancake, duck and pancake", "duck-pancake-filled")
        name("teriyaki chicken, chicken teriyaki", "chicken-teriyaki")
        name("sesame chicken, lemon chicken, orange chicken, honey chicken, korean fried chicken", "crispy-chilli-chicken-or-beef")
        name("sparerib, spare rib, chinese spare rib, bbq rib, bbq spare rib, rack of rib", "pork-spare-ribs-barbecue-style-homemade")
        name("kebab, doner, doner kebab, lamb doner, lamb doner kebab, chicken doner, chicken doner kebab, doner wrap, doner kebab wrap, kebab wrap", "doner-kebab-in-pitta-with-salad shish-kebab-in-pitta-bread-with-salad")
        name("shish kebab, chicken shish, chicken shish kebab, lamb shish, lamb shish kebab, chicken kebab", "shish-kebab-in-pitta-bread-with-salad doner-kebab-in-pitta-with-salad")
        name("doner meat, kebab meat, doner kebab meat", "doner-kebabs-meat-only")
        name("falafel wrap, falafel and houmous wrap, falafel kebab, falafel pitta", "falafel-wrap")
        name("sandwich", "ham-salad-sandwich cheese-and-pickle-sandwich chicken-salad-sandwich tuna-mayonnaise-sandwich")
        name("ham salad sandwich", "ham-salad-sandwich")
        name("bacon sandwich, bacon cob, bacon barm, bacon bun, bacon butty, bacon roll, bacon bap, bacon sarnie", "bacon-sandwich-buttered-white-bread")
        name("ham sandwich, ham roll, ham bap, ham cob, ham barm", "ham-sandwich-buttered-white-bread ham-salad-sandwich")
        name("cheese sandwich, cheese roll, cheese bap, cheese cob, cheese barm, cheese butty", "cheese-sandwich-buttered-white-bread cheese-and-pickle-sandwich")
        name("ham and cheese sandwich, cheese and ham sandwich, ham and cheese roll, cheese and ham roll, ham and cheese bap, cheese and ham bap", "ham-and-cheese-sandwich-buttered-white-bread")
        name("chicken sandwich, chicken mayonnaise sandwich", "chicken-mayonnaise-sandwich-white-bread chicken-salad-sandwich")
        name("sausage sandwich, sausage butty, sausage bap, sausage bun, sausage cob, sausage barm, lorne sausage roll, square sausage roll, lorne roll", "sausage-sandwich-buttered-white-bread")
        name("tuna sandwich", "tuna-mayonnaise-sandwich")
        name("turkey sandwich", "turkey-sandwich-buttered-white-bread turkey-and-stuffing-sandwich")
        name("turkey and stuffing sandwich, turkey and cranberry sandwich, turkey stuffing and cranberry sandwich, turkey dinner sandwich, christmas dinner sandwich, christmas sandwich", "turkey-and-stuffing-sandwich")
        name("egg sandwich", "egg-mayonnaise-sandwich fried-egg-sandwich")
        name("fried egg sandwich, fried egg roll, fried egg butty, fried egg bap, fried egg bun, fried egg barm, fried egg sarnie, egg roll, egg bap, egg butty, egg banjo", "fried-egg-sandwich")
        name("egg and cress sandwich, egg mayo and cress sandwich", "egg-mayonnaise-sandwich")
        name("omelette", "omelette-plain omelette-cheese spanish-omelette")
        name("cheese omelette, ham and cheese omelette, cheese and ham omelette", "omelette-cheese")
        name("ham omelette, mushroom omelette, onion omelette, tomato omelette, vegetable omelette", "omelette-plain omelette-cheese")
        name("egg white omelette", "egg-white-omelette")
        name("cheese toastie, toastie, toasted cheese sandwich, grilled cheese, grilled cheese sandwich, cheese panini", "cheese-toastie")
        name("ham and cheese toastie, cheese and ham toastie, ham and cheese panini, cheese and ham panini, croque monsieur", "ham-and-cheese-toastie")
        name("cheese on toast", "cheese-on-toast")
        name("tuna melt, tuna and cheese toastie, tuna cheese melt, tuna melt panini", "tuna-melt")
        name("blt, blt sandwich", "bacon-lettuce-and-tomato-sandwich")
        name("prawn sandwich, prawn mayo sandwich, prawn mayonnaise sandwich", "prawn-mayonnaise-sandwich")
        name("chicken and bacon sandwich, bacon and chicken sandwich", "chicken-and-bacon-sandwich")
        name("bacon and egg sandwich, egg and bacon sandwich, bacon and egg roll, egg and bacon roll, bacon and egg bap, bacon and egg butty", "bacon-and-egg-sandwich")
        name("pulled pork sandwich, pulled pork burger, pulled pork bun, pulled pork roll", "pulled-pork-sandwich")
        name("philly cheesesteak, cheesesteak, philly cheese steak", "philly-cheesesteak")
        name("cheese and tomato sandwich, tomato and cheese sandwich", "cheese-and-tomato-sandwich")
        name("peanut butter sandwich, pb sandwich", "peanut-butter-sandwich")
        name("cheese salad sandwich, cheese salad roll, cheese salad bap, cheese salad cob", "cheese-salad-sandwich")
        name("tuna and sweetcorn sandwich, tuna sweetcorn sandwich, tuna mayo and sweetcorn sandwich, tuna and sweetcorn roll, tuna sweetcorn roll, tuna and sweetcorn baguette, tuna sweetcorn baguette, tuna mayo and sweetcorn baguette", "tuna-and-sweetcorn-sandwich")
        name("beef sandwich, roast beef sandwich, beef roll, roast beef roll, beef bap, roast beef bap, hot beef roll, beef and horseradish sandwich, roast beef and horseradish sandwich, beef and mustard sandwich, roast beef and mustard sandwich", "beef-sandwich")
        name("corned beef sandwich, corned beef roll, corned beef butty, corned beef bap, corned beef and pickle sandwich, corned beef and onion sandwich, corned beef and tomato sandwich", "corned-beef-sandwich")
        name("crisp sandwich, crisp butty, crisp roll, crisp bap, crisp sarnie", "crisp-sandwich")
        name("peanut butter and jam sandwich, peanut butter and jelly sandwich, peanut butter jam sandwich", "peanut-butter-and-jam-sandwich")
        name("jam sandwich, jam butty", "jam-sandwich")
        name("chicken wrap, chicken salad wrap, chicken mayo wrap, chicken and avocado wrap, chicken and bacon wrap", "chicken-wrap")
        name("chicken caesar wrap, caesar wrap, chicken and caesar wrap", "chicken-caesar-wrap")
        name("tuna mayo, tuna mayonnaise", "tuna-mayonnaise")
        name("sweet and sour chicken, sweet and sour chicken ball", "sweet-and-sour-chicken")
        name("sweet and sour pork", "sweet-and-sour-pork-battered-takeaway")
        name("sushi, sushi box, sushi set, sushi platter", "sushi-vegetable sushi-salmon-nigiri")
        name("nigiri, salmon nigiri, prawn nigiri", "sushi-salmon-nigiri sushi-tuna-nigiri")
        name("tuna nigiri", "sushi-tuna-nigiri")
        name("prawn cocktail, prawn cocktail starter", "prawn-cocktail")
        name("cocktail sausage", "cocktail-sausages")
        name("blini, smoked salmon blini, salmon blini", "blini-with-smoked-salmon")
        name("vol au vent, mushroom vol au vent, chicken vol au vent, prawn vol au vent", "vol-au-vent-filled")
        name("canape", "vol-au-vent-filled blini-with-smoked-salmon")
        name("enchilada", "enchiladas-beef-homemade")
        name("beef stroganoff, stroganoff", "beef-stroganoff-homemade")
        name("goulash", "goulash-homemade")
        name("chicken chasseur", "chicken-chasseur-homemade")
        name("coq au vin", "coq-au-vin-homemade")
        name("beef bourguignon, boeuf bourguignon", "beef-bourguignon-homemade")
        name("beef wellington", "beef-wellington-homemade")
        name("lancashire hotpot, hotpot, hot pot", "lancashire-hotpot-homemade")
        name("beef stew and dumplings, stew and dumplings", "stew-beef-with-dumplings-homemade")
        name("corned beef hash", "corned-beef-hash-homemade")
        name("kedgeree", "kedgeree-homemade")
        name("liver and onions", "liver-and-onions-homemade")
        name("liver and bacon", "liver-and-bacon-homemade")
        name("mushroom risotto, cheese risotto", "risotto")
        name("tomato pasta, pasta with tomato sauce, pasta and tomato sauce, pasta in tomato sauce, spaghetti with tomato sauce, pasta pomodoro, pasta arrabbiata", "pasta-with-tomato-sauce")
        name("pesto pasta, pasta with pesto, pasta and pesto, pasta pesto", "pasta-with-pesto")
        name("tuna pasta, tuna mayo pasta, pasta with tuna, tuna and sweetcorn pasta", "tuna-pasta")
        name("pasta bake, tuna pasta bake, chicken pasta bake, cheese and tomato pasta bake", "pasta-bake")
        name("hunters chicken, hunter chicken, bbq chicken melt", "hunter-s-chicken")
        name("carbonara, pasta carbonara, spaghetti carbonara", "spaghetti-carbonara")
        name("chicken casserole, chicken stew", "chicken-casserole")
        name("sausage casserole, sausage stew", "casserole-sausage-homemade")
        name("stir fry, chicken stir fry, chicken and vegetable stir fry, chicken and veg stir fry", "chicken-stir-fry prawn-stir-fry vegetable-stir-fry")
        name("prawn stir fry, king prawn stir fry", "prawn-stir-fry")
        name("vegetable stir fry, veg stir fry, veggie stir fry", "vegetable-stir-fry")
        name("tofu stir fry, tofu and vegetable stir fry", "tofu-stir-fry")
        name("chicken salad, grilled chicken salad, salad with chicken", "chicken-salad")
        name("tuna salad, tinned tuna salad", "tuna-salad")
        name("prawn salad, king prawn salad", "prawn-salad")
        name("salmon salad, grilled salmon salad, baked salmon salad", "salmon-salad")
        name("mackerel salad, smoked mackerel salad", "smoked-mackerel-salad")
        name("ham salad", "ham-salad")
        name("egg salad, boiled egg salad", "egg-salad")
        name("halloumi salad, grilled halloumi salad", "halloumi-salad")
        name("pulled pork, bbq pulled pork", "pulled-pork")
        name("sweet potato fry, sweet potato chip", "sweet-potato-fries")
        name("steak sandwich, steak baguette, steak ciabatta, steak roll, steak and onion sandwich, steak and onion baguette", "steak-sandwich")
    }

    /** In a recipe a chilli isn't a bowl of it, and lamb hasn't been roasted. */
    private val ingredients = FoodsByName {
        name("steak mince, lean beef mince, lean mince, lean minced beef, lean ground beef", "beef-mince-lean-5-fat beef-mince-12-fat")
        name("standard beef mince", "beef-mince-standard")
        name("lamb cutlet, rack of lamb", "lamb-best-end-neck-cutlets-lean-and-fat lamb-chops-loin")
        name("lamb, diced lamb, lamb shoulder, shoulder of lamb, lamb neck, stewing lamb, lamb leg, leg of lamb", "lamb-stewing-lean-and-fat lamb-shoulder-lean-and-fat lamb-mince")
        name("beef, diced beef, stewing beef, stewing steak, braising beef, braising steak, chuck steak, beef chuck, beef shin", "stewing-beef-lean beef-braising-steak-lean-and-fat")
        name("pork, diced pork", "pork-diced-lean-and-fat pork-fillet pork-loin-steak-lean")
        name("pork shoulder, shoulder of pork", "pork-shoulder-joint-collar-lean-and-fat")
        name("chicken, diced chicken, chicken fillet, chicken breast fillet", "chicken-breast-skinless chicken-thighs-skinless")
        name("chicken thigh fillet, skinless chicken thigh, boneless chicken thigh, chicken thigh", "chicken-thighs-skinless chicken-thighs-with-skin")
        name("chicken wing", "chicken-wing-quarter-meat-and-skin")
        name("duck, whole duck", "duck-meat-fat-and-skin")
        name("whole chicken", "roast-chicken-meat-only whole-roast-chicken-with-skin")
        name("white cabbage, green cabbage, savoy cabbage", "cabbage")
        name("turkey mince, minced turkey, ground turkey, turkey", "turkey-meat-average turkey-breast")
        name("turkey steak, turkey escalope, turkey fillet, turkey breast steak, diced turkey", "turkey-breast")
        name("ground pork", "pork-mince")
        name("ground lamb", "lamb-mince")
        name("gammon steak, gammon joint", "gammon")
        name("sausage", "pork-sausages")
        name("chorizo ring, cooking chorizo, chorizo sausage, cooking chorizo sausage", "chorizo")
        name("pork tenderloin", "pork-fillet")
        name("anchovy, anchovy fillet", "anchovies-canned-in-oil-drained")
        name("lardon, bacon lardon, bacon", "streaky-bacon back-bacon")
        name("prawn, raw prawn, raw king prawn, tiger prawn", "king-prawns")
        name("chilli, red chilli, chilli pepper, birds eye chilli", "red-chilli")
        name("green chilli, jalapeno, jalapeno pepper, serrano chilli", "peppers-capsicum-chilli-green red-chilli")
        name("pepper, bell pepper, mixed pepper, romano pepper, sweet pepper, pointed pepper", "red-pepper green-pepper yellow-pepper")
        name("scallion, salad onion, green onion", "spring-onions-bulbs-and-tops")
        name("echalion shallot, banana shallot", "shallots")
        name("ginger, root ginger, ginger root, ginger puree", "ginger-fresh")
        name("fennel, fennel bulb, bulb fennel", "fennel-florence")
        name("pumpkin, pumpkin puree", "pumpkin-flesh-only")
        name("sweetcorn cob, corn cob, ear corn, ear of corn, sweetcorn on the cob", "corn-on-the-cob")
        name("cooking apple, bramley apple, bramley", "apples-cooking-flesh-only-peeled")
        name("pearl barley", "barley-pearl")
        name("rice, white rice, long grain rice, jasmine rice, thai rice", "white-rice-long-grain white-rice-basmati")
        name("basmati, basmati rice, white basmati rice", "white-rice-basmati")
        name("risotto rice, paella rice", "arborio-rice")
        name("potato, floury potato, baking potato, maris piper potato, king edward potato", "potatoes-white new-potatoes")
        name("cheddar, mature cheddar, cheddar cheese, mature cheddar cheese, cheese, grated cheese", "cheddar-cheese")
        name("parmesan cheese, pecorino, pecorino romano, grana padano, parmigiano, parmigiano reggiano", "parmesan")
        name("heavy cream, heavy whipping cream", "double-cream")
        name("vegetable shortening, shortening, trex, crisco, cooking fat", "cooking-fat-compound-not-polyunsaturated")
        name("stock, chicken stock, vegetable stock, beef stock, lamb stock, fish stock, ham stock", "stock-chicken-ready-made-retail")
        name("pizza dough", "pizza-base")
        name("chocolate, plain chocolate, cooking chocolate, chocolate chip, dark chocolate chip, plain chocolate chip, chocolate chunk, dark chocolate chunk, semisweet chocolate chip", "dark-chocolate milk-chocolate")
        name("milk chocolate chip, milk chocolate chunk", "milk-chocolate")
        name("white chocolate chip, white chocolate chunk", "white-chocolate")
        name("yeast, dried yeast, dried active yeast, fast action dried yeast, fast action yeast, instant yeast", "yeast-dried")
        name("cocoa, cocoa powder", "cocoa-powder")
        name("ricotta", "cheese-ricotta")
        name("wine, white wine, dry white wine", "white-wine-dry red-wine")
        name("brandy, cognac, calvados, kirsch, rum, dark rum, white rum, spiced rum, vodka, gin, tequila, whisky, whiskey, bourbon", "spirits-40")
        name("bun, burger bun, hamburger bun", "white-roll-soft brioche-bun")
        name("naan bread", "naan")
        name("flour tortilla", "tortilla-wrap")
        name("breadcrumb, fresh breadcrumb, white breadcrumb", "white-bread-sliced")
        name("dry breadcrumb, dried breadcrumb, panko, panko breadcrumb, golden breadcrumb", "breadcrumbs-dried")
        name("tomato paste", "tomato-puree")
        name("black treacle", "treacle-black")
        name("sesame oil, toasted sesame oil", "oil-sesame")
        name("condensed milk, sweetened condensed milk", "milk-condensed-whole-sweetened")
        name("evaporated milk", "milk-evaporated-whole")
        name("suet, beef suet, shredded suet", "suet-shredded")
        name("vegetable suet", "suet-vegetable-reduced-fat suet-shredded")
        name("sugar, granulated sugar, caster sugar, golden caster sugar, icing sugar, superfine sugar, powdered sugar, confectioner sugar, confectioners sugar", "white-sugar")
        name("raspberry jam, strawberry jam, apricot jam, blackberry jam, seedless raspberry jam, redcurrant jelly", "jam")
        name("gravy granule, beef gravy granule, chicken gravy granule, vegetable gravy granule, gravy powder", "gravy-instant-granules")
        name("jelly, jelly cube, strawberry jelly, raspberry jelly, orange jelly, lime jelly", "jelly-cubes")
        name("flour, white flour", "plain-flour")
        name("sultana, raisin", "sultanas raisins")
        name("noodle", "egg-noodles rice-noodles")
        name("bean", "kidney-beans")
    }

    fun likeliestKeys(words: List<String>): List<String> = foods.called(words).ifEmpty { CoffeeShop.likeliestKeys(words) }

    fun likeliestKeysInRecipes(words: List<String>): List<String> = ingredients.called(words)

    fun isMeantBy(words: List<String>, food: Food): Boolean {
        val likeliest = likeliestKeys(words)
        return if (likeliest.isEmpty()) FoodRanker.isThatKind(words, food.name) else food.key in likeliest
    }

    /** "Chicken and bacon sandwich" ends in one of these, so it is one food. */
    private val dishes = (
        "sandwich toastie wrap baguette panini roll bagel burger pizza pie pasty quiche tart soup salad curry stew casserole risotto lasagne omelette crisp cake pudding crumble " +
            "cheesecake trifle smoothie shake milkshake juice squash sauce dressing dip stuffing bar biscuit cookie muffin loaf gravy sausage kebab sub bap melt bake pancake " +
            "mcmuffin mcwrap butty sarnie burrito taco fajita quesadilla ramen gyoza"
        ).split(' ').toSet()

    private val placeAtTheEnd = Regex("^(.+) (?:from|at) ($CHAINS|$SHOPS)$")

    /** "Nuggets from McDonald's" as "McDonald's nuggets", which is how foods are called. */
    internal fun withPlaceFirst(name: String): String = name.replace(placeAtTheEnd, "$2 $1")

    private val place = Regex("$CHAINS|$SHOPS")

    fun isPlace(name: String): Boolean = place.matches(name)

    fun isDish(word: String): Boolean = Synonyms.canonical(word) in dishes

    private const val ONE = "\\b(?:(?:an?|the|my|one) )?"
    private const val TRIMMINGS = "roast potatoes, yorkshire pudding, carrots, broccoli, gravy"
    private const val CHRISTMAS_TRIMMINGS = "roast potatoes, 2 pigs in blankets, stuffing, roast parsnips, brussels sprouts, carrots, gravy, cranberry sauce"
    private const val MEATLESS_TRIMMINGS = "roast potatoes, stuffing, roast parsnips, brussels sprouts, carrots, gravy, cranberry sauce"
    private const val WITH_TRIMMINGS = "(?: (?:with|and) (?:all )?(?:(?:of )?the )?trimmings)"
    private const val NOT_PART_OF_A_NAME = "\\b(?! (?!(?:and|with|for|at|on|plus|then|but) )[a-z])"
    private const val MEATS = "chicken|beef|lamb|pork|turkey|gammon|ham|duck|goose"
    private const val PUT_ON_A_BARBECUE = "(?:steak|chop|thigh|drumstick|leg|breast|shank|sausage|kebab|skewer|prawn)s?|pork belly|salmon|mackerel|halloumi|corn cob"
    private const val DISHES = "sandwich|sarnie|toastie|baguette|wrap|roll|bap|pie|pasta|curry|soup|salad|stew|casserole|risotto|stir fry|pizza"
    private const val CHRISTMAS_DINNER = "(?:christmas|xmas) (?:dinner|lunch|roast)(?: leftovers)?"
    private const val SUNDAY_ROAST = "(?:sunday (?:roast|dinner|lunch)|roast dinner|(?:sunday |toby )?carvery(?: (?:roast|dinner|lunch|meal))?)"
    private const val LISTED_DINNER =
        "$ONE(?:$CHRISTMAS_DINNER|$SUNDAY_ROAST)(?::| (?:with|of)(?=.*\\b(?:$MEATS|nut roast)\\b)(?=.*\\b(?:potato|potatoes|roasties|veg|vegetables)\\b))"
    private const val CHAINS = "mcdonald'?s|maccies|kfc|burger king|bk|costa|starbucks|caffe nero|nero|pret|nando'?s|domino'?s|pizza hut|pizza express|papa john'?s|wagamama|leon|harvester|hungry horse|toby carvery|prezzo|wetherspoons?|spoons"
    private const val SHOPS = "tesco|sainsbury'?s|boots|asda|morrisons|co-?op|waitrose|greggs|subway|superdrug|m ?(?:&|and|n) ?s|marks (?:&|and) spencers?|wh ?smith|spar|lidl|aldi|iceland"
    private const val CRISPS_AND_DRINK = "packet of crisps, bottle of coke"

    internal const val OMELETTE = "((?:(?:cheese|ham|bacon|mushroom|onion|tomato|spinach|plain|and|&) )*omelet(?:te)?s?)"
    private const val START_OF_FOOD = "(?<=^|, |\\b(?:and|an?|my|the|with|had|\\d|two|three) )"
    private const val AND = "(?:(?:and|&|n|'n'?) )"

    private const val WITH_SKIN = "with (?:(?:the|its|their) )?(?:crispy )?skins?(?: (?:left )?on)?"

    private val dishesInFull = listOf(
        Regex("\\b(chicken (?:breast|thigh)s?(?: fillets?)?|roast(?:ed)? chicken),? \\(?(?:$WITH_SKIN\\b|skin[- ]on\\b)\\)?") to "skin-on $1",
        Regex("\\bskin on (?=chicken (?:breast|thigh))") to "skin-on ",
        Regex(",? \\(?(?:$WITH_SKIN|(?:without|no) (?:the )?skin|skins? (?:off|removed))\\b\\)?") to "",
        Regex("\\b$OMELETTE (?:made )?(?:with|from|of|using) (\\d|two|three|four) eggs?,? and ") to "$2 egg $1 with ",
        Regex("\\b$OMELETTE (?:made )?(?:with|from|of|using) (\\d|two|three|four) eggs?\\b") to "$2 egg $1",
        Regex("(?<=omelettes? with )ham cheese\\b") to "ham, cheese",
        Regex("\\b(?:\\d|two|three|four|five|six)[- ]egg white omelette\\b") to "egg white omelette",
        Regex("\\bcheese salad(?=$|,| and | with )") to "cheese, salad",
        Regex("(?<=\\b(?:mayo|mayonnaise|salad|pickle) )(?:rolls?|buns?|baps?|barms?|cobs?|sarnies?|butty|butties)\\b|(?<=\\b(?:tuna|chicken|turkey|pork|stuffing|onion|tomato) )(?:baps?|barms?|cobs?|sarnies?|butty|butties)\\b") to "sandwich",
        Regex("\\bsausages? eggs?,? $AND?chips\\b") to "sausages, 2 fried eggs, chips",
        Regex("\\b(ham|gammon|steak|bacon|spam),? eggs?,? $AND?chips\\b") to "$1, 2 fried eggs, chips",
        Regex("(?<=^|, |\\band )eggs?,? $AND?chips\\b") to "2 fried eggs, chips",
        Regex("\\bpie,? $AND?mash,? $AND?liquor\\b") to "steak pie, mash, 100g white sauce",
        Regex("${START_OF_FOOD}pie,? $AND?mash\\b") to "steak pie, mash",
        Regex("${START_OF_FOOD}pie,? $AND?chips\\b") to "steak pie, chip shop chips",
        Regex("\\bneeps,? $AND?tatties\\b") to ", boiled swede, mashed potato",
        Regex("\\btatties\\b") to "mashed potato",
        Regex("${START_OF_FOOD}(?:99|ninety[- ]nine)s?(?: (?:ice creams?|cones?|cornets?))?(?:(?: with)?(?: an?)? flakes?)?(?=$|,| and )") to "flake cone",
        Regex("\\b(?:mr )?(?:whippy|ice cream)(?: cone| cornet)? with an? flake\\b") to "flake cone",
        Regex("(?<!\\bcadburys? )\\broses\\b(?=$|,| and )") to "cadbury roses",
        Regex("(?<=^|, |\\b(?:and|with) )pickles\\b(?=$|,| and )") to "gherkins",
        Regex("\\bsqueeze of (?:fresh )?(lemon|lime)\\b(?: juice\\b)?") to "teaspoon of $1 juice",
        Regex("\\b(?:share|sharing|sharer|family)(?:[- ]size)?(?: size)? (?=bags?\\b)") to "sharing ",
        Regex("\\b1/4 pounder") to "quarter pounder",
        Regex("\\b(?:\\d|three|five|mixed) bean chill?i\\b") to "bean chilli",
        Regex("\\bfamily pack of ") to "",
        Regex("\\bmulti[- ]?pack (?=(?:bag|packet)s?\\b)") to "small ",
        Regex("\\bpouch of (?:microwave )?rice\\b") to "pack of microwave rice",
        Regex("(?<!\\b(?:and|salmon) )\\bcream cheese bagel\\b") to "bagel with cream cheese",
        Regex("\\bporridge(?: oats)? made with (?!(?:just )?water\\b)") to "porridge with ",
        Regex("(?<!\\bblack )\\b(coffees?|teas?|americanos?) with (?:an? )?(?:splash|dash|drop|bit|little)(?: of)? (?=[a-z -]*\\bmilk\\b)") to "$1 with ",
        Regex("\\bbolognese sauce \\(?with (?:meat|mince|beef)\\b\\)?") to "bolognese sauce",
        Regex("\\bhot chocolate with marshmallows and (?:whipped )?cream\\b") to "hot chocolate with cream, marshmallows",
        Regex("(?<=\\b(?:pancake|crepe)s? with )lemon\\b(?! juice)") to "lemon juice",
        Regex("\\bafter eight mints?\\b") to "after eight",
        Regex("(?<=^|\\b(?:cup|mug) of )lemon $AND?ginger$") to "lemon and ginger tea",
        Regex("^rice $AND?peas$") to "caribbean rice and peas",
        Regex("\\b(jerk|goat|oxtail|mutton|plantain)\\b([^,]*?)(?: (?:with|and))? rice $AND?peas\\b") to "$1$2, caribbean rice and peas",
        Regex("\\b(?:bangers|sausages?),? $AND?mash\\b") to "sausages, mash",
        Regex("\\bcheese (?:and|&|n|'n'?) (?:biscuits|crackers)\\b") to "cheese, crackers",
        Regex("\\bcookies (?:and|&|n|'n'?) cream\\b") to "cookies cream",
        Regex("\\bspaghetti (?:(?:and|&|with) )?meatballs\\b") to "spaghetti, meatballs",
        Regex("\\b(?:sweet ?)?corn on the cobs?\\b") to "corn cob",
        Regex("\\b(?:toasted|grilled) (ham (?:and|&) cheese|cheese (?:and|&) ham|tuna (?:and|&) cheese) (?:sandwich|sarnie)") to "$1 toastie",
        Regex("$START_OF_FOOD(?:bbq|barbecue|barbeque)(?:'?d)? (?=(?:(?:$MEATS|sirloin|rump|fillet|ribeye|halloumi|king) )*(?:$PUT_ON_A_BARBECUE)(?=$|,| and | with ))") to "barbecued ",
        Regex("\\bdippy (?=eggs?\\b)") to "boiled ",
        Regex("\\bburger (?:with )?(?:no|without)(?: an?| the)? bun\\b") to "burger patty",
        Regex("\\bpb ?(?:&|and|n)? ?j\\b(?: (?:sandwich|sarnie))?(?! on\\b)") to "peanut butter and jam sandwich",
        Regex("\\b(?:(?:toast|toasted|buttered) )?soldiers\\b") to "toast with butter",
        Regex("\\b(?:beans and cheese|cheese and beans|cheesy beans) on\\b") to "cheese, beans on",
        Regex("\\bbourbons\\b") to "bourbon biscuits",
        Regex("(?<!\\b(?:spring|collard|mustard|salad) )\\bgreens\\b") to "spring greens",
        Regex("\\bchicken rice\\b(?=$|,| and | with )|\\b(?<=(?:grilled|roast|baked|poached|steamed|boiled) )chicken rice\\b") to "chicken, rice",
        Regex("\\bwhole (?:rotisserie )?chicken(?=$|,| and | with )") to "whole roast chicken",
        Regex("(?<=^|, |and )(jam|marmalade|honey|(?:peanut )?butter|marmite|vegemite|nutella|chocolate spread|lemon curd|cream cheese) on ((?:(?:white|brown|wholemeal|granary|seeded|sourdough) )?)toast\\b")
            to "2 slices of $2toast with $1",
        Regex("\\bnoodles (?:with|and) (?=(?:an? |\\d )?(?:(?:fried|boiled|poached|scrambled) )?eggs?\\b)") to "noodles, ",
        Regex("\\b(?:left ?over|last night['’]?s|yesterday['’]?s) (?=(?:$MEATS)(?:$|,| and | with )(?![^,]*\\b(?:$DISHES)\\b))|\\bcold (?=(?:chicken|turkey|beef|lamb|pork)(?:$|,| and | with ))") to "roast ",
        Regex("\\b(?:cold (?!(?:brew|press|pressed|coffee|drink|water|cuts?|meats?|smoked)\\b)|warm )(?=\\w)") to "",
        Regex("\\b(?:irish|scottish) breakfast tea\\b") to "tea",
        Regex("\\bleft ?over (?=\\w)") to "",
        // One egg goes on one slice, and cheese or avocado on toast is a dish of its own.
        Regex("(?<!\\b(?:cheese|egg|avocado|avo)) on ((?:(?:white|brown|wholemeal|granary|seeded|sourdough) )?)toast\\b") to ", 2 slices of $1toast",
        Regex("\\bfish (?:(?:and|&|n|'n'?|with) chips|supper)\\b|\\bchippy tea\\b") to "chip shop fish, chip shop chips",
        Regex("\\b(doner|donner|kebab|shish|kebab meat|doner meat|donner meat|saveloy|battered sausage) (?:and|&|n|with) chips\\b") to "$1, chip shop chips",
        Regex("\\bgin (and|&|n) tonic\\b|\\bg ?(&|and|n) ?t\\b") to "gin, 150ml tonic water",
        Regex("\\b(vodka|rum|whisky|bourbon) (and|&|n) (coke|cola|lemonade)\\b") to "$1, 150ml $3",
        Regex("\\bmac (and|&|n|'n'?) cheese\\b") to "macaroni cheese",
        Regex("\\bpb ?(&|and) ?j\\b") to "peanut butter, jam",
        Regex("\\bchips (?:and|&|n|with|in) (curry sauce|gravy)\\b") to "chip shop chips, $1",
        Regex("\\bitalian b\\.?m\\.?t\\b") to "classic bmt",
        Regex("\\b(subway|footlong|(?:6|six)[- ]inch)\\b([^,]*?) chicken teriyaki\\b") to "$1$2 legendary teriyaki",
        Regex("\\b1\\d[- ]?inch (?=[^,]*\\bpizza)") to "large ",
        Regex("\\b[6-9][- ]?inch (?=[^,]*\\bpizza)") to "small ",
        Regex("\\b(?:6|six)[- ]inch (?:subway )?") to "subway ",
        Regex("$ONE(?:(?:$SHOPS) )?meal deal(?: (?:with|of)|:)") to "",
        Regex("$LISTED_DINNER (?=(?:$MEATS)(?:,| and |$))") to "roast ",
        Regex(LISTED_DINNER) to "",
        Regex("$ONE(?:$CHRISTMAS_DINNER|$SUNDAY_ROAST) (?:with|of) (?:roast )?($MEATS)\\b") to "roast $1 dinner",
    )

    private val mealsAsMostPeopleHaveThem = listOf(
        Regex("^(ready salted|salt $AND?vinegar|cheese $AND?onion)$") to "$1 crisps",
        Regex("$ONE(?:full |cooked )?(?:vegan (?:breakfast|full english|fry[- ]?up)|vegan english breakfast)\\b") to
            "2 vegan sausages, 2 hash browns, baked beans, mushrooms, tomato, 2 slices of toast",
        Regex("$ONE(?:full |cooked )?(?:vegetarian|veggie) (?:(?:full )?english(?: breakfast)?|(?:cooked )?breakfast|fry[- ]?up)\\b") to
            "2 vegetarian sausages, 2 fried eggs, 2 hash browns, baked beans, mushrooms, tomato, 2 slices of toast",
        Regex("$ONE(?:(?:full|cooked) )?scottish breakfast\\b|${ONE}full scottish\\b") to
            "2 rashers of bacon, 2 sausages, 2 fried eggs, slice of black pudding, potato scone, baked beans, tomato, slice of toast",
        Regex("$ONE(?:ulster fry|(?:(?:full|cooked) )?(?:northern )?irish breakfast|full irish)\\b(?! tea)") to
            "2 rashers of bacon, 2 sausages, 2 fried eggs, slice of black pudding, potato farl, slice of soda bread, tomato",
        Regex("$ONE(?:(?:full|cooked) (?:(?:english|welsh) )?breakfast|(?:full )?(?:english|welsh) breakfast|full (?:english|welsh)|fry[- ]?up)\\b(?! tea)") to
            "2 rashers of bacon, 2 sausages, 2 fried eggs, baked beans, mushrooms, tomato, 2 slices of toast",
        Regex("$ONE(?:(?:vegetarian|veggie|vegan) (?:$CHRISTMAS_DINNER|$SUNDAY_ROAST)|nut roast (?:(?:christmas|xmas|sunday) )?(?:dinner|lunch))$WITH_TRIMMINGS?|${ONE}nut roast$WITH_TRIMMINGS") to
            "nut roast, $MEATLESS_TRIMMINGS",
        Regex("$ONE(?:$CHRISTMAS_DINNER|(?:roast )?turkey (?:roast )?dinner)$WITH_TRIMMINGS?$NOT_PART_OF_A_NAME|$ONE(?:roast )?turkey$WITH_TRIMMINGS") to
            "roast turkey, $CHRISTMAS_TRIMMINGS",
        Regex("${ONE}roast ($MEATS) dinner$WITH_TRIMMINGS?$NOT_PART_OF_A_NAME") to "roast $1, $TRIMMINGS",
        Regex("$ONE($MEATS) roast dinner$WITH_TRIMMINGS?$NOT_PART_OF_A_NAME") to "roast $1, $TRIMMINGS",
        Regex("${ONE}roast ($MEATS)$WITH_TRIMMINGS") to "roast $1, $TRIMMINGS",
        Regex("([^,]*\\b(?:sandwich|wrap|sub|baguette|panini|toastie|salad|pasta|pasta pot|steak bake|sausage roll)) meal deals?\\b") to "$1, $CRISPS_AND_DRINK",
        Regex("$ONE(?:(?:$SHOPS) )?meal deals?\\b") to "sandwich, $CRISPS_AND_DRINK",
        Regex("$ONE$SUNDAY_ROAST$WITH_TRIMMINGS?$NOT_PART_OF_A_NAME") to "roast chicken, $TRIMMINGS",
        Regex("${ONE}cheese ?board$NOT_PART_OF_A_NAME") to "cheese, crackers, grapes",
        Regex("\\b(?:eggy bread|french toast)\\b") to "white bread, egg, butter",
        Regex("$ONE(?:piece|bit) of fruit\\b") to "apple",
        Regex("\\bpieces of fruit\\b") to "apples",
    )

    /** @property isGuess when it lists what is usually on such a plate, and not what was said. */
    data class InFull(val text: String, val isGuess: Boolean)

    /** "Bangers and mash" as the foods it is made of. */
    fun inFull(text: String): InFull {
        fun String.with(replacements: List<Pair<Regex, String>>) = replacements.fold(this) { all, (short, long) -> all.replace(short, long) }
        val asSaid = text.lowercase().with(dishesInFull)
        val all = asSaid.with(mealsAsMostPeopleHaveThem)
        return InFull(all, isGuess = all != asSaid)
    }

    val keys: Set<String> get() = foods.keys + ingredients.keys + CoffeeShop.keys
}
