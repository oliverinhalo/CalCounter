package app.calcounter.domain

object Synonyms {
    private val groups = listOf(
        "yogurt yoghurt yoghourt yoghert yogert yougurt yogourt", "houmous hummus humous humus houmus hommus", "chilli chili chile", "doughnut donut", "mayonnaise mayo mayonaise mayonase", "prawn shrimp", "aubergine eggplant", "courgette zucchini",
        "omelette omelet omlette omlet omellete", "ketchup catsup", "barbecue bbq barbeque", "vegetable veg", "poppadom papadum papadom poppadum", "lasagne lasagna lasanga lasange lasagnia", "pitta pita", "whisky whiskey",
        "potato spud", "wholemeal wholewheat", "gram gm", "dal dahl daal dhal", "chickpea garbanzo", "mangetout snowpea", "banger sausage", "margarine marg", "pasty pastie",
        "mcdonald mcd maccy macca macdonald", "caffe cafe", "doner donner donor", "naan nan", "saag sag", "christmas xmas",
        "chapati chapatti chappati roti", "pancake crepe",
        // So often misspelt that some packs are too, which would otherwise be all that is found.
        "mozzarella mozarella mozzerella mozerella mozarela", "cappuccino capuccino cappucino cappuchino capuchino", "espresso expresso", "caesar ceasar caeser cesar",
        "spaghetti spagetti spagheti spagehtti", "bolognese bolognaise bolognase bolagnese", "jalapeno jalepeno jalapino", "biryani biriyani", "turmeric tumeric", "weetabix weetbix weetabics",
        "prosciutto proscuitto prosciuto", "parmesan parmesean parmasan parmesian", "tzatziki tzaziki tatziki", "gnocchi gnochi", "avocado avacado",
        "halloumi haloumi halumi", "ciabatta ciabata", "chorizo chorizzo choritzo", "quinoa quiona", "tortilla tortila tortillia", "croissant croisant crossiant", "shawarma shwarma schwarma",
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
        name("guinness, stout, murphys, beamish, hop house 13", "stout-guinness")
        name("carling, fosters, carlsberg, coors, amstel, tennents, bud light, becks, grolsch, pravha", "lager premium-lager")
        name(
            "stella, stella artois, heineken, peroni, moretti, birra moretti, madri, san miguel, cobra, cobra beer, corona, budweiser, bud, kronenbourg, kronenbourg 1664, estrella, estrella damm, asahi, tiger beer, " +
                "cruzcampo, camden hells, staropramen, red stripe, sol beer, desperados, modelo, kingfisher, singha, chang beer, menabrea, poretti, pilsner, pilsner urquell, brooklyn lager, lost lager, brewdog lost lager",
            "premium-lager lager",
        )
        name(
            "london pride, doom bar, greene king ipa, john smiths, boddingtons, tetleys, newcastle brown ale, newcastle brown, spitfire, ghost ship, timothy taylor, timothy taylor landlord, landlord, tribute, real ale, golden ale, " +
                "amber ale, brown ale, mild ale",
            "bitter ale-strong",
        )
        name("old speckled hen, hobgoblin, abbot ale, proper job, punk ipa, brewdog punk ipa, brewdog, neck oil, beavertown neck oil, gamma ray, hazy jane, brewdog hazy jane, session ipa, hazy ipa, new england ipa, wheat beer, erdinger", "ale-strong bitter")
        name("alcohol free beer, alcohol free lager, non alcoholic beer, heineken 0 0, guinness 0 0, peroni 0 0, birra moretti 0 0, moretti 0 0, becks blue, corona cero, lucky saint, nanny state, brewdog nanny state", "alcohol-free-lager")
        name("strongbow, thatchers, thatchers gold, thatchers haze, inchs, inchs cider, aspall, aspalls, scrumpy, dry cider, apple cider", "cider-dry cider-sweet")
        name("strongbow dark fruit, dark fruit, dark fruits, kopparberg, old mout, rekorderlig, bulmers, magners, fruit cider, pear cider, perry, strawberry and lime cider, berry cider", "cider-sweet cider-dry")
        name(
            "gordons, gordons gin, beefeater, beefeater gin, bombay sapphire, tanqueray, hendricks, hendricks gin, whitley neill, pink gin, smirnoff, absolut, absolut vodka, grey goose, ciroc, au vodka, jack daniels, jd, jim beam, jameson, " +
                "bells whisky, famous grouse, johnnie walker, glenfiddich, scotch whisky, malt whisky, single malt, captain morgan, bacardi, havana club, kraken, sailor jerry, spiced rum, dark rum, white rum, hennessy, courvoisier, jose cuervo",
            "spirits-40",
        )
        name("malibu, southern comfort, tia maria, kahlua, archers, peach schnapps, sourz, tequila rose, sloe gin", "liqueurs-low-medium-strength")
        name("yellow tail, echo falls, hardys, barefoot, blossom hill, casillero del diablo, mcguigan, campo viejo, 19 crimes, jam shed, trivento, wolf blass, jacobs creek, rioja, malbec, merlot, shiraz, cabernet sauvignon, pinot noir, chianti", "red-wine")
        name("oyster bay, villa maria, sauvignon blanc, pinot grigio, chardonnay, chablis, chenin blanc, albarino, picpoul", "white-wine-dry")
        name("whispering angel, echo falls rose, zinfandel, zinfandel rose, provence rose", "wine-rose-medium")
        name("cider", "cider-dry cider-sweet")
        name("wine", "red-wine white-wine-dry sparkling-white-wine wine-rose-medium")
        name("mulled wine, gluhwein", "mulled-wine")
        name("prosecco, champagne, cava, fizz, babycham", "sparkling-white-wine")
        name("vodka, gin, rum, whisky, brandy, tequila, spirit, bourbon, shot", "spirits-40")
        name("juice, fruit juice", "orange-juice apple-juice pineapple-juice-unsweetened cranberry-fruit-juice-drink tomato-juice")
        name("pineapple juice", "pineapple-juice-unsweetened")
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
        name("red bull, redbull", "energy-drink")
        name("monster, monster energy, monster energy drink, monster drink, original monster", "off:5060166690007 energy-drink")
        name("monster zero, white monster, monster ultra, sugar free monster, monster energy ultra, diet monster", "off:5060335635174")
        name("huel, huel shake, huel powder, huel black", "off:5060495116490")
        name("huel drink, bottle of huel, huel ready to drink, huel bottle", "off:5060925290752")
        name("frijj, chocolate frijj, chocolate frijj milkshake, frijj milkshake", "off:4025500287344")
        name("strawberry frijj", "off:4025500287405")
        name("banana frijj", "off:4025500287429")
        name("horlicks, cup of horlicks, mug of horlicks, horlicks with milk, malted milk drink", "horlicks-powder-made-up-with-semi-skimmed-milk")
        name("ovaltine, cup of ovaltine, mug of ovaltine, ovaltine with milk", "ovaltine-powder-made-up-with-semi-skimmed-milk")
        name("babyccino, babycino, kids frothy milk", "babyccino")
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
        name("coconut water", "coconut-water")
        name("diet lemonade, sugar free lemonade", "lemonade-diet")
        name("raspberry lemonade, cloudy lemonade, pink lemonade", "lemonade")
        name("indian tonic, indian tonic water", "tonic-water")
        name("spring water, still spring water, sparkling spring water", "water")
        name("orange squash, blackcurrant squash, apple and blackcurrant squash, summer fruit squash", "squash-no-added-sugar squash")
        name("cranberry juice drink", "cranberry-fruit-juice-drink")
        name("strawberry and banana smoothie", "smoothie-fruit")
        name("whey isolate, whey protein isolate, chocolate whey protein, vanilla whey protein, vanilla protein, chocolate protein powder, vanilla protein powder, plant protein, plant protein powder, pea protein, vegan protein powder", "protein-powder")
        name("collagen, collagen peptide", "collagen-powder")
        name("instant hot chocolate", "hot-chocolate")
        name("soda water, sparkling mineral water", "water")
        name("lemon green tea, jasmine green tea, green tea with lemon", "green-tea")
        name("cloudy apple juice, pressed apple juice", "apple-juice")
        name("peach iced tea, peach ice tea, lemon iced tea", "iced-tea")
        name("mango and passion fruit smoothie, berry smoothie, strawberry smoothie", "smoothie-fruit")
        name("clear whey, clear whey isolate, clear protein, soy protein isolate, soya protein isolate, banana whey protein, strawberry whey protein", "protein-powder")
        name("marine collagen", "collagen-powder")
        name("ginger kombucha, raspberry kombucha", "kombucha")
        name("turmeric shot", "ginger-shot")
        name("root beer", "root-beer")
        name("clear whey protein, pea protein isolate, strawberry whey, chocolate whey, vanilla whey", "protein-powder")
        name("chocolate milkshake, vanilla milkshake", "milkshake-thick")
        name("tropical juice drink", "tropical-juice")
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
        name("penne, fusilli, tagliatelle, linguine, rigatoni, farfalle, conchiglie, orecchiette, pappardelle, fettuccine, cavatappi, orzo, pasta shell, pasta twist, pasta tube, pasta bow, pasta quill, penne pasta, fusilli pasta, orzo pasta, conchiglie pasta", "white-pasta")
        name("fresh pasta, fresh egg pasta, fresh tagliatelle, egg tagliatelle, fresh penne, fresh fusilli", "fresh-egg-pasta")
        name("wholewheat spaghetti, wholewheat penne, wholewheat fusilli, wholewheat fusilli pasta, wholewheat penne pasta, brown pasta", "wholewheat-pasta")
        name("spinach and ricotta tortellini, spinach and ricotta tortelloni, spinach and ricotta ravioli", "pasta-egg-fresh-filled-with-green-vegetables-herbs-and-cheese")
        name("medium egg noodle, fine egg noodle, thick egg noodle", "egg-noodles")
        name("rice stick, rice vermicelli, vermicelli, vermicelli noodle, rice vermicelli noodle, vermicelli rice noodle, flat rice noodle", "rice-noodles")
        name("easy cook rice, easy cook long grain rice", "white-rice-easy-cook")
        name("corn flake", "cornflakes")
        name("berry granola, super berry granola, honey granola", "granola")
        name("fruit and nut muesli", "muesli")
        name("white sourdough, seeded sourdough, sourdough loaf", "sourdough-bread")
        name("sourdough crumpet", "crumpets")
        name("brioche burger bun", "brioche-bun")
        name("white bap, soft white roll, finger roll", "white-roll-soft")
        name("hot dog bun", "hot-dog-roll")
        name("tiger loaf, tiger bloomer, tiger roll, giraffe bread", "tiger-bread")
        name("wholemeal wrap, wholemeal tortilla wrap", "tortilla-wrap")
        name("plain naan, plain naan bread", "naan")
        name("garlic and coriander naan bread", "garlic-naan")
        name("all butter croissant, butter croissant", "croissant")
        name("chocolate croissant", "pain-au-chocolat")
        name("sprinkle, sugar sprinkle, rainbow sprinkle, sugar strand, hundreds and thousands", "sprinkles")
        name("choc ice, vanilla choc ice", "choc-ice")
        name("american pancake, american style pancake, buttermilk pancake, blueberry pancake", "american-pancakes")
        name("strong white bread flour, strong white flour, bread flour", "flour-wheat-bread-strong-white")
        name("strawberry conserve, blackcurrant jam, raspberry conserve", "jam")
        name("manuka honey, hot honey, orange blossom honey, clear honey, runny honey, set honey", "honey")
        name("crunchy peanut butter, smooth peanut butter", "peanut-butter")
        name("belgian bun", "belgian-bun")
        name("iced finger, iced bun, iced finger bun", "iced-finger-bun")
        name("crouton", "croutons")
        name("crusty roll, crusty white roll, white crusty roll, crusty bread roll, crusty bap, crusty cob", "bread-rolls-white-crusty")
        name("wholemeal bap, brown bap, brown roll, wholemeal roll, wholemeal bread roll", "bread-rolls-wholemeal")
        name("wholemeal farmhouse, medium sliced wholemeal, wholemeal loaf", "wholemeal-bread-sliced")
        name("white farmhouse, white farmhouse loaf, white bloomer, medium sliced white, white loaf", "white-bread-sliced")
        name("penne rigate, spirali, trofie, casarecce, gluten free spaghetti, gluten free pasta, gluten free penne, gluten free fusilli", "white-pasta")
        name("wholewheat couscous, giant couscous, cous cous, giant cous cous, wholewheat cous cous", "couscous")
        name("microwave rice, microwave basmati rice, microwavable basmati rice, microwave long grain rice, rice pouch", "microwave-rice")
        name("wholegrain basmati and wild rice, basmati and wild rice", "white-rice-basmati")
        name("jumbo oat, jumbo scottish oat, jumbo porridge oat, instant oat", "porridge-oats")
        name("honey nut corn flake, honey nut cornflake", "crunchy-nut-cornflakes")
        name("bran stick", "bran-flakes")
        name("super nutty granola, nutty granola, protein granola", "granola")
        name("plain bagel, sesame bagel", "bagel")
        name("seville orange marmalade, orange marmalade, thin cut marmalade", "marmalade")
        name("strawberry preserve, raspberry preserve, apricot jam, plum jam", "jam")
        name("wildflower honey, acacia honey", "honey")
        name("wholegrain rice, long grain brown rice", "brown-rice")
        name("petit pain, white baguette, sourdough baguette", "baguette")
        name("brioche loaf", "brioche-bun")
        name("white sourdough bloomer, sourdough bloomer, seeded sourdough loaf, sourdough seeded loaf", "sourdough-bread")
        name("all butter scone", "scone-plain")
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
        name("red leicester, red leicester cheese", "cheese-red-leicester")
        name("double gloucester, double gloucester cheese", "cheese-double-gloucester")
        name("emmental, emmental cheese, emmenthal, swiss cheese, swiss cheese slice", "cheese-emmental")
        name("philadelphia light, light philadelphia, philly light, low fat philadelphia, light soft cheese, light cream cheese", "soft-cheese-light")
        name("mascarpone, mascarpone cheese", "cheese-mascarpone")
        name("blue stilton, mature blue stilton, stilton cheese", "cheese-stilton-blue")
        name("mature cheddar slice, cheddar slice, cheese slice", "cheddar-cheese")
        name("grated mozzarella, mozzarella slice", "mozzarella-grated")
        name("greek style salad cheese, greek salad cheese", "feta")
        name("greek style yogurt, greek style natural yogurt", "greek-yogurt")
        name("fat free natural yogurt, low fat natural yogurt", "natural-yogurt-low-fat")
        name("greek yogurt with honey, honey greek yogurt, greek style honey yogurt", "greek-style-yogurt-with-honey")
        name("sour cream, soured cream", "soured-cream")
        name("light coconut milk, reduced fat coconut milk", "coconut-milk-reduced-fat-retail")
        name("olive spread", "reduced-fat-spread")
        name("oat barista, barista oat milk", "oat-milk")
        name("vanilla ice cream", "vanilla-ice-cream")
        name("raspberry ripple, raspberry ripple ice cream, strawberry ice cream", "strawberry-ice-cream")
        name("lemon sorbet, raspberry sorbet, mango sorbet", "sorbet")
        name("gouda, gouda cheese, gouda slice", "gouda")
        name("edam slice", "edam")
        name("roquefort, roquefort cheese", "cheese-roquefort")
        name("clotted cream, cornish clotted cream", "cream-fresh-clotted")
        name("strawberry milk, strawberry milkshake, strawberry flavoured milk", "milk-flavoured-pasteurised-strawberry-banana")
        name("banana milk, banana flavoured milk", "banana-milk")
        name("chocolate milk, chocolate flavoured milk", "milk-flavoured-pasteurised-chocolate")
        name("chocolate protein shake, vanilla protein shake, strawberry protein shake", "protein-shake")
        name("low fat cottage cheese, fat free cottage cheese, natural cottage cheese, fat free natural cottage cheese", "cheese-cottage-plain-reduced-fat")
        name("cottage cheese with onion and chive", "cottage-cheese")
        name("fat free greek style yogurt, fat free greek style natural yogurt", "natural-yogurt-low-fat")
        name("natural kefir, kefir yogurt, strawberry kefir", "kefir")
        name("vanilla custard, fresh custard", "custard")
        name("long life milk, long life semi-skimmed milk, uht milk", "milk-semi-skimmed")
        name("long life skimmed milk", "milk-skimmed")
        name("mature grated cheese, grated mature cheddar", "cheddar-cheese")
        name("lighter mature cheese, lighter mature cheddar, lighter cheddar", "cheddar-reduced-fat")
        name("mint choc chip, mint choc chip ice cream, mint chocolate chip ice cream", "mint-choc-chip-ice-cream")
        name("vanilla soft scoop, soft scoop vanilla", "vanilla-ice-cream")
        name("belgian chocolate ice cream, triple chocolate ice cream, chocolate brownie ice cream", "chocolate-ice-cream-luxury")
        name("feta cheese, greek feta, greek feta cheese", "feta")
        name("strawberry yogurt, raspberry yogurt, peach yogurt, cherry yogurt", "yogurt-whole-milk-fruit fruit-yogurt-low-fat")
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
        name("squid ring", "squid calamari-coated-in-batter")
        name("turkey mince, minced turkey", "turkey-mince")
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
        name("chicken mini fillet, mini chicken fillet, chicken breast mini fillet, mini chicken breast fillet, roast chicken breast, roast chicken breast fillet", "chicken-breast-skinless")
        name("chicken breast slice, roast chicken breast slice, sliced chicken, cooked chicken breast slice", "chicken-slices")
        name("southern fried chicken", "fried-chicken-takeaway")
        name("chicken bite, chicken steak, breaded chicken steak, breaded chicken fillet, breaded chicken goujon, southern fried chicken goujon, southern fried chicken tender, southern fried chicken steak, southern fried chicken strip, buttermilk chicken tender, battered chicken nugget, katsu chicken bite, chicken karaage, karaage", "breaded-chicken")
        name("crispy shredded chicken", "crispy-chilli-chicken-or-beef")
        name("buffalo wing, buffalo chicken wing, hot and spicy chicken wing, hot wing", "chicken-wings-barbecued")
        name("back bacon, smoked back bacon, unsmoked back bacon, back bacon rasher, smoked bacon, unsmoked bacon, smoked back bacon rasher, unsmoked back bacon rasher", "back-bacon")
        name("smoked streaky bacon, smoked bacon lardon, pancetta", "streaky-bacon")
        name("smoked gammon steak, unsmoked gammon steak, smoked gammon joint, unsmoked gammon joint", "gammon")
        name("smoked ham, wafer thin ham, honey roast ham, wafer thin cooked ham", "ham")
        name("prosciutto, prosciutto crudo, prosciutto di parma, parma ham, serrano ham", "parma-ham")
        name("salami milano, milano salami", "salami")
        name("cumberland sausage, lincolnshire sausage, cumberland pork sausage, lincolnshire pork sausage, thick pork sausage, thick sausage", "pork-sausages")
        name("pork cocktail sausage", "cocktail-sausages")
        name("beef sirloin, beef sirloin steak", "sirloin-steak-lean")
        name("beef rump steak, flat iron steak, beef medallion steak, medallion steak, bavette steak, hanger steak", "rump-steak-lean")
        name("beef fillet steak", "fillet-steak-lean")
        name("beef ribeye steak", "ribeye-steak")
        name("beef steak mince", "beef-mince-12-fat")
        name("lean beef steak mince, 5% fat beef mince, 5% lean beef steak mince", "beef-mince-lean-5-fat")
        name("beef quarter pounder", "beef-burger")
        name("pork shoulder steak", "pork-shoulder-steaks-collar-lean-and-fat")
        name("breaded cod, breaded cod fillet, chunky breaded cod fillet", "breaded-cod-baked")
        name("breaded haddock, breaded haddock fillet, breaded fish, breaded fish fillet", "fish-in-breadcrumbs-haddock")
        name("beer battered cod, beer battered cod fillet", "battered-cod-fillet")
        name("smoked haddock, smoked haddock fillet", "haddock-flesh-only-smoked")
        name("scottish smoked salmon", "smoked-salmon")
        name("crab, crab meat, white crab meat, crabmeat, dressed crab", "crab-purchased-cooked")
        name("tinned crab, canned crab, tinned crab meat", "crab-canned-in-brine-drained")
        name("pink salmon, tinned salmon, canned salmon, tinned pink salmon", "salmon-pink-canned-in-brine-drained")
        name("peeled king prawn, raw peeled king prawn", "king-prawns")
        name("cold water prawn, cooked prawn, small prawn, peeled prawn", "prawns-small-cooked")
        name("tempura prawn, tempura king prawn, king prawn tempura, prawn tempura", "tempura-prawns")
        name("tuna chunk, tuna chunk in spring water, tuna chunk in brine, tuna steak in spring water, tinned tuna in spring water", "tuna-in-brine-drained")
        name("tuna in sunflower oil, tuna chunk in sunflower oil, tuna in olive oil", "tuna-in-oil-drained")
        name("mackerel in tomato sauce, tinned mackerel in tomato sauce, mackerel fillet in tomato sauce", "mackerel-in-tomato-sauce")
        name("cod fishcake, cod fish cake", "fish-cakes")
        name("chicken fillet, chicken breast fillet", "chicken-breast-skinless")
        name("chicken thigh fillet, skinless chicken thigh", "chicken-thighs-skinless")
        name("lardon, bacon lardon", "streaky-bacon")
        name("raw king prawn", "king-prawns")
        name("lean diced beef, diced beef, extra lean diced beef", "stewing-beef-lean")
        name("roast chicken slice", "chicken-slices")
        name("chicken popper, breaded chicken mini fillet, breaded chicken breast fillet, battered chicken dipper, breaded chicken burger, southern fried chicken fillet, southern fried chicken mini fillet", "breaded-chicken")
        name("chicken thighs and drumsticks", "chicken-thighs-with-skin")
        name("chicken drumstick, bbq chicken drumstick", "chicken-drumsticks")
        name("yakitori chicken skewer, bbq chicken skewer, chicken yakitori", "chicken-skewers")
        name("bacon medallion, smoked bacon medallion, unsmoked bacon medallion", "bacon-medallions")
        name("cooked ham, dry cured ham, breaded ham, wiltshire cured ham, peppered ham, honey ham, oak smoked ham", "ham")
        name("diced pancetta", "streaky-bacon")
        name("salame milano, milano salame, saucisson sec", "salami")
        name("beef pastrami", "pastrami")
        name("pork loin medallion", "pork-loin-medallions-lean")
        name("sausage meat, sausagemeat", "pork-sausage-meat")
        name("caramelised onion sausage, caramelised onion pork sausage, pork and apple sausage, pork and bramley apple sausage, jumbo pork sausage, jumbo sausage", "pork-sausages")
        name("wagyu burger, beef smash burger, steak burger, aberdeen angus burger, aberdeen angus beef burger", "beef-burger")
        name("lean turkey mince", "turkey-mince")
        name("whole chicken", "whole-roast-chicken-with-skin")
        name("beef silverside, silverside of beef", "roast-beef-topside-lean")
        name("rib eye steak, steak rib eye", "ribeye-steak")
        name("smoked salmon slice, oak smoked salmon, scottish oak smoked salmon", "smoked-salmon")
        name("salmon fishcake, salmon fish cake", "salmon-fish-cakes")
        name("red salmon, wild pacific red salmon, tinned red salmon", "salmon-red-canned-in-brine-drained")
        name("wild pacific pink salmon", "salmon-pink-canned-in-brine-drained")
        name("wild salmon fillet, boneless salmon fillet, salmon side", "salmon-fillet")
        name("fresh sardine", "sardines-flesh-only")
        name("fresh tuna", "tuna-steak")
        name("sardine in olive oil", "sardines-canned-in-olive-oil-drained")
        name("sardine in spring water, sardine in brine", "sardines-canned-in-brine-drained")
        name("anchovy fillet, anchovy fillet in olive oil, anchovy", "anchovies-canned-in-oil-drained")
        name("tuna steak in brine, tuna steak with brine", "tuna-in-brine-drained")
        name("tuna steak in sunflower oil, tuna steak with sunflower oil", "tuna-in-oil-drained")
        name("peppered smoked mackerel, peppered smoked mackerel fillet, hot smoked mackerel", "smoked-mackerel")
        name("cooked mussel", "mussels-purchased-cooked")
        name("cod loin", "cod-fillet")
        name("breaded white fish, breaded white fish fillet", "fish-in-breadcrumbs-haddock")
        name("battered haddock, battered haddock fillet", "battered-cod-fillet")
        name("cod fish finger, chunky cod fish finger", "fish-fingers")
        name("cooked and peeled prawn, cooked king prawn, cooked and peeled king prawn", "prawns-small-cooked")
        name("fish roe", "roe-cod-hard")
        name("cooked ham slice, breaded ham slice, honey roast ham slice", "ham")
        name("corned beef slice", "corned-beef")
        name("unsmoked streaky bacon, streaky bacon rasher, smoked streaky bacon rasher", "streaky-bacon")
        name("turkey meatball", "chicken-meatballs")
        name("basa fillet, white fish fillet, fish fillet", "cod-fillet")
        name("turkey burger, turkey breast burger", "turkey-burger")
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
        name("fresh chilli, fresh red chilli", "red-chilli")
        name("fresh pea", "peas-fresh")
        name("coriander, fresh coriander", "coriander-leaves-fresh")
        name("bean chilli, vegetable chilli, veggie chilli, vegetarian chilli, vegan chilli, lentil chilli, bean and lentil chilli", "chilli-bean-and-lentil-homemade chilli-vegetable-homemade")
        name("quorn chilli, quorn mince chilli", "chilli-quorn-homemade")
        name("red onion, white onion, brown onion, yellow onion", "onions")
        name("white cabbage, green cabbage, savoy cabbage", "cabbage")
        name("lettuce, green lettuce, iceberg lettuce, romaine lettuce, little gem, little gem lettuce", "lettuce")
        name("red tomato, ripe tomato, salad tomato, vine tomato, beef tomato", "tomatoes")
        name("olive, green olive, pitted green olive", "olives-green black-olives")
        name("black olive, pitted black olive", "black-olives")
        name("salad, side salad, green salad", "mixed-side-salad-no-dressing")
        name("sprout", "brussels-sprouts")
        name("frozen vegetable, frozen mixed vegetable, steamed vegetable, boiled vegetable, steamed mixed vegetable", "vegetables-mixed-frozen")
        name("edamame, edamame bean", "beans-edamame-frozen")
        name("vegetable, mixed vegetable, stir fry vegetable, stir fried vegetable", "vegetables-mixed-stir-fry-type-frozen vegetables-takeaway")
        name("sweetcorn, sweet corn, corn", "sweetcorn-canned corn-on-the-cob")
        name("rice", "white-rice-basmati white-rice-long-grain brown-rice")
        name("white rice", "white-rice-basmati white-rice-long-grain")
        name("pasta", "white-pasta spaghetti wholewheat-pasta")
        name("noodle", "egg-noodles rice-noodles")
        name("tortellini, ravioli, filled pasta, tortelloni", "pasta-egg-fresh-filled-with-cheese-only pasta-egg-fresh-filled-with-meat")
        name("oil, cooking oil", "olive-oil vegetable-oil sunflower-oil")
        name(
            "frylight, fry light, cooking spray, frylight spray, fry light spray, frylight cooking spray, fry light cooking spray, frylight oil, spray oil, oil spray, spray light, cooking oil spray, " +
                "olive oil spray, olive oil cooking spray, sunflower oil spray, sunflower oil cooking spray, rapeseed oil spray, vegetable oil spray, coconut oil spray, avocado oil spray, low calorie spray",
            "cooking-spray-1-cal",
        )
        name("mayonnaise", "mayonnaise mayonnaise-reduced-fat")
        name("ketchup, tomato sauce, red sauce", "tomato-ketchup")
        name("pasta sauce, tomato pasta sauce", "tomato-pasta-sauce")
        name("soup", "tomato-soup-cream-of vegetable-soup chicken-soup-cream-of")
        name("tomato soup", "tomato-soup-cream-of tomato-soup-fresh")
        name("fresh tomato soup, fresh soup", "tomato-soup-fresh")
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
        name("pickle, sweet pickle, relish, branston, branston pickle, ploughmans pickle", "pickle-sweet")
        name("pickled onion, silverskin onion, silverskin", "onions-pickled-drained")
        name("carrot stick, carrot baton", "carrots")
        name("carrot and swede, swede and carrot, swede and carrot mash", "carrot-and-swede-mash")
        name("onion bhaji, bhaji", "pakora-bhajia-onion-homemade")
        name("pakora", "vegetable-pakora")
        name("dumpling, suet dumpling", "dumplings-homemade")
        name("samosa", "vegetable-samosa meat-samosas-takeaway")
        name("meat samosa, lamb samosa", "meat-samosas-takeaway")
        name("raita", "raita-homemade")
        name("hollandaise, hollandaise sauce", "hollandaise-sauce-homemade")
        name("sauce", "tomato-ketchup brown-sauce mayonnaise barbecue-sauce chilli-sauce tomato-pasta-sauce soy-sauce")
        name("cheese sauce", "cheese-sauce-made-with-semi-skimmed-milk-homemade")
        name("blue cheese dip, blue cheese dressing, blue cheese sauce", "dressing-blue-cheese")
        name("mushroom sauce, creamy mushroom sauce", "mushroom-sauce")
        name("parsley sauce", "parsley-sauce")
        name("garlic butter, garlic and herb butter", "garlic-butter")
        name("pepperoni, pepperoni slice, sliced pepperoni", "pepperoni")
        name("tabbouleh, tabouleh, tabouli, tabbouleh salad", "tabouleh")
        name("dolmades, dolma, dolmas, dolmade, stuffed vine leaf, stuffed grape leaf", "vine-leaves-stuffed-with-rice")
        name("jollof rice, jollof", "jollof-rice")
        name("peri peri chip, peri chip, peri peri fry, peri salted chip, nandos peri peri chip", "menu:nandos-chips chips-chip-shop")
        name("white wine sauce, white wine and cream sauce, white sauce, bechamel", "white-sauce-savoury-made-with-semi-skimmed-milk-homemade")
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
        name("baby potato, baby new potato", "new-potatoes")
        name("crinkle cut chip, straight cut chip, steak cut chip, chunky chip, triple cooked chip", "oven-chips")
        name("dauphinoise, dauphinoise potato, potato gratin", "potato-dauphinoise")
        name("petit pois, petits pois", "peas-frozen")
        name("chestnut mushroom, button mushroom, portobello mushroom", "mushrooms")
        name("baby plum tomato", "cherry-tomatoes")
        name("plum tomato, tinned plum tomato, peeled plum tomato", "chopped-tomatoes-canned")
        name("wild rocket", "rocket")
        name("salad leaf, mixed salad leaf, baby leaf salad, mixed leaf salad, italian style salad, leafy salad", "mixed-salad-leaves")
        name("pickled gherkin", "gherkins")
        name("black bean, tinned black bean, black bean in water", "black-beans-canned")
        name("cannellini bean, tinned cannellini bean, cannellini bean in water", "beans-cannellini-canned-drained")
        name("red kidney bean in water, kidney bean in water", "kidney-beans")
        name("butter bean in water", "butter-beans")
        name("chickpea in water", "chickpeas")
        name("carrot in water, tinned carrot", "carrots-young-canned-in-water-drained")
        name("sweetcorn in water", "sweetcorn-canned")
        name("yellow split pea, split pea", "peas-split-dried")
        name("hash brown bite", "hash-browns")
        name("sage and onion stuffing mix, stuffing mix", "stuffing")
        name("light mayonnaise, lighter mayonnaise", "mayonnaise-reduced-fat")
        name("aioli, garlic mayonnaise", "mayonnaise")
        name("creamy coleslaw", "coleslaw")
        name("reduced fat coleslaw, light coleslaw", "coleslaw-with-reduced-calorie-dressing-retail")
        name("light houmous, reduced fat houmous", "houmous-reduced-fat")
        name("red pepper houmous, sweet chilli houmous, caramelised onion houmous, lemon and coriander houmous", "houmous")
        name("light soy sauce, dark soy sauce", "soy-sauce")
        name("dijon mustard, english mustard, wholegrain mustard, french mustard", "mustard")
        name("sweet chilli", "sweet-chilli-sauce")
        name("piri piri sauce, peri peri sauce", "peri-peri-sauce")
        name("green pesto, basil pesto, pesto alla genovese", "pesto-green")
        name("red pesto, sundried tomato pesto", "pesto-red")
        name("tahini", "tahini-paste")
        name("chicken gravy, beef gravy, onion gravy", "gravy")
        name("medium curry powder, mild curry powder, hot curry powder", "curry-powder-mixed-flavours")
        name("green curry paste, red curry paste, thai green curry paste, thai red curry paste", "thai-curry-paste")
        name("tomato and basil sauce, tomato and basil pasta sauce, tomato and chilli pasta sauce, bolognese pasta sauce, arrabbiata sauce, arrabiata sauce", "tomato-pasta-sauce")
        name("sweet and sour sauce", "sauce-chinese-cook-in-sweet-sour")
        name("tikka masala cooking sauce, tikka masala sauce, korma sauce", "korma-or-tikka-masala-sauce")
        name("tomato and basil soup", "tomato-soup-fresh")
        name("pea and ham soup", "soup-pea-and-ham-homemade")
        name("broccoli and stilton soup", "soup-broccoli-and-stilton-carton-chilled")
        name("balsamic, balsamic vinegar", "balsamic-vinegar")
        name("baking potato", "jacket-potato")
        name("extra virgin olive oil", "olive-oil")
        name("peppercorn sauce, pepper sauce", "peppercorn-sauce")
        name("garlic paste", "garlic-puree")
        name("borlotti bean", "borlotti-beans-canned")
        name("mixed bean, mixed bean salad", "mixed-beans-canned")
        name("refried bean", "refried-beans")
        name("black eye bean, black eyed bean, blackeye bean", "beans-blackeye-whole-dried")
        name("brown lentil, green lentil in water", "green-lentils")
        name("stock cube, beef stock cube, chicken stock cube, vegetable stock cube, lamb stock cube, fish stock cube, ham stock cube", "stock-cube")
        name("stock pot, beef stock pot, chicken stock pot, vegetable stock pot", "stock-gel")
        name("kecap manis, ketjap manis, sweet soy", "sweet-soy-sauce")
        name("sake, shaoxing, shaoxing wine, shaoxing rice wine, chinese rice wine, chinese cooking wine, cooking sake", "rice-wine")
        name("buckwheat noodle, soba", "soba-noodles")
        name("quail egg, quails egg", "eggs-quail-whole")
        name("rack of lamb, lamb rack", "lamb-rack-of-lean-and-fat")
        name("doubanjiang, toban djan, chilli bean paste, chilli bean sauce", "off:0078895731033")
        name("five spice, five spice powder, chinese five spice, chinese five spice powder", "off:4088600147116")
        name("mung bean", "beans-mung-whole-dried")
        name("artichoke heart, artichoke", "artichoke-hearts")
        name("caper", "capers")
        name("kalamata olive", "kalamata-olives")
        name("cornichon", "gherkins")
        name("pickled beetroot, sliced beetroot, sliced pickled beetroot", "pickled-beetroot-sliced")
        name("pickled red cabbage", "pickled-red-cabbage")
        name("quinoa", "quinoa quinoa-cooked")
        name("cooked quinoa, quinoa pouch, red and white quinoa", "quinoa-cooked")
        name("maris piper, maris piper potato, white potato, red potato, king edward potato", "potatoes-white")
        name("skin on fries, frites", "oven-chips")
        name("curly fry, curly fries", "curly-fries")
        name("cavolo nero", "curly-kale")
        name("sliced mixed pepper, mixed pepper", "red-pepper")
        name("silken tofu, firm tofu, super firm tofu, smoked tofu, extra firm tofu", "tofu")
        name("hot sauce, hot pepper sauce, buffalo sauce", "hot-sauce")
        name("sriracha, sriracha sauce, sriracha mayo sauce", "sriracha")
        name("white miso, miso", "miso-paste")
        name("garlic and herb sauce, garlic dip", "garlic-and-herb-dip")
        name("worcester sauce, worcestershire sauce", "worcestershire-sauce")
        name("cider vinegar, apple cider vinegar, white wine vinegar, red wine vinegar, rice vinegar", "vinegar")
        name("toasted sesame oil, pure sesame oil", "oil-sesame")
        name("cold pressed rapeseed oil, extra virgin rapeseed oil", "rapeseed-oil")
        name("light olive oil, light in colour olive oil, italian extra virgin olive oil", "olive-oil")
        name("bramley apple sauce", "apple-sauce-homemade")
        name("gravy granule, onion gravy granule, chicken gravy granule", "gravy-instant-granules")
        name("turkey gravy", "gravy")
        name("arrabbiata pasta sauce, tomato and herb pasta sauce", "tomato-pasta-sauce")
        name("korma cooking sauce, butter chicken cooking sauce, tikka masala curry sauce", "korma-or-tikka-masala-sauce")
        name("chip shop curry sauce, katsu sauce", "curry-sauce")
        name("sun dried tomato pesto", "pesto-red")
        name("garlic powder, garlic granule", "garlic-granules")
        name("oxtail soup", "soup-oxtail-canned")
        name("breaded onion ring, beer battered onion ring, battered onion ring", "onion-rings")
        name("sriracha chilli sauce, sriracha hot chilli sauce", "sriracha")
        name("lambs lettuce, butterhead lettuce, gem lettuce", "lettuce")
        name("pea shoot", "mixed-salad-leaves")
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
        name("dried apricot", "dried-apricots")
        name("fig, fresh fig", "figs-whole-green-fruit")
        name("prune", "prunes-pitted")
        name("pomegranate, pomegranate seed", "pomegranate-flesh-and-pips")
        name("passion fruit, passionfruit", "passion-fruit-flesh-and-pips")
        name("fruit salad, fruit, fresh fruit, mixed fruit, fruit bowl, fruit pot, fruit cup", "fruit-salad-homemade")
        name("pistachio, pistachio nut", "pistachio-nuts-kernel-only")
        name("tangerine, clementine, mandarin, easy peeler", "satsuma-or-clementine")
        name("fudge", "fudge-homemade")
        name("dairy milk, cadbury dairy milk, cadburys dairy milk, dairy milk bar, cadbury dairy milk bar, dairy milk chocolate bar", "off:7622300743536")
        name("galaxy bar, galaxy chocolate bar, galaxy smooth milk bar", "off:5000159470292")
        name("flake, cadbury flake, chocolate flake", "off:50201013")
        name("chewing gum, gum, sugar free gum, stick of gum, piece of gum, bubblegum, bubble gum", "chewing-gum-sugar-free")
        name("toffee apple, candy apple, caramel apple", "toffee-apple")
        name("banoffee pie, banoffee, banoffi pie", "pie-banoffee")
        name("key lime pie, lime pie", "key-lime-pie")
        name("chocolate fudge cake, hot chocolate fudge cake, fudge cake", "cake-chocolate-fudge")
        name("pineapple fritter", "pineapple-fritter")
        name("pea fritter, pea and mint fritter", "off:00458931")
        name("ben and jerry, ben and jerrys ice cream, ben jerry", "off:8711327370708")
        name("crunchie mcflurry, flake mcflurry, dairy milk mcflurry, creme egg mcflurry, caramel mcflurry, biscoff mcflurry, mcflurry", "menu:mcdonalds-oreo-mcflurry menu:mcdonalds-smarties-mcflurry menu:mcdonalds-maltesers-mcflurry")
        name("banana fritter", "banana-fritter")
        name("chia pudding, chia seed pudding, chia pot", "chia-pudding")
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
        name("tart, custard tart, egg custard tart, egg custard, pastel de nata, portuguese custard tart, egg tart", "custard-tart")
        name("sundae, ice cream sundae, knickerbocker glory", "knickerbocker-glory-homemade chocolate-nut-sundae")
        name("chocolate sundae, chocolate fudge sundae, hot fudge sundae", "chocolate-nut-sundae")
        name("eve pudding", "pudding-eve-s-pudding-homemade")
        name("smarties, smartie", "smartie-type-sweets")
        name("mint, polo mint", "peppermints")
        name("fresh mint", "mint-fresh")
        name("wine gum, fruit gum, jelly baby", "fruit-gums-jellies")
        name("fruit pastille", "fruit-pastilles")
        name("date", "dates-dried medjool-dates")
        name("pitted date", "dates-dried")
        name("chopped apricot", "dried-apricots")
        name("pineapple slice, pineapple piece, pineapple chunk, pineapple ring", "pineapple pineapple-canned-in-juice-whole-contents")
        name("tinned pineapple, pineapple in juice, pineapple slice in juice, pineapple chunk in juice", "pineapple-canned-in-juice-whole-contents")
        name("passata, tomato passata, rustica passata", "passata")
        name("tinned peach, peach slice, peach in juice, peach slice in juice", "peaches-canned-in-juice-whole-contents")
        name("peach slice in light syrup, peach slice in syrup, peach in syrup", "peaches-canned-in-syrup-whole-contents")
        name("sea bream, sea bream fillet", "bream-sea")
        name("medjool date", "medjool-dates")
        name("chopped date", "dates-dried")
        name("pitted prune", "prunes-pitted")
        name("soft apricot, soft dried apricot", "dried-apricots")
        name("frozen raspberry, raspberry", "raspberries")
        name("almond flour, ground almond", "ground-almonds")
        name("salted cashew, roasted cashew, roasted and salted cashew, roasted cashew nut, salted cashew nut", "cashew-nuts")
        name("salted pistachio, roasted pistachio, roasted and salted pistachio", "pistachios-roasted-and-salted")
        name("monkey nut, roasted monkey nut", "peanuts-plain")
        name("sweet and salty popcorn, sweet and salted popcorn, sweet and salt popcorn", "popcorn-sweet")
        name("ready salted crisp, cheese and onion crisp, salt and vinegar crisp, prawn cocktail crisp, smoky bacon crisp", "potato-crisps")
        name("chocolate rice cake, milk chocolate rice cake, dark chocolate rice cake", "chocolate-rice-cakes")
        name("milk chocolate digestive, dark chocolate digestive", "chocolate-digestive")
        name("bourbon biscuit, bourbon cream", "bourbon-creams")
        name("oaty, oat biscuit", "oat-biscuits")
        name("all butter shortbread, all butter shortbread finger, shortbread finger", "shortbread")
        name("triple chocolate cookie, double chocolate cookie, white chocolate cookie, milk chocolate cookie, salted caramel cookie", "chocolate-chip-cookies")
        name("salted caramel brownie, chocolate fudge brownie", "chocolate-brownie")
        name("cherry bakewell tart", "tarts-bakewell-iced-retail")
        name("chocolate eclair, eclair", "pastries-chocolate-eclairs-cream-filled-retail")
        name("sultana scone", "scone-fruit")
        name("bramley apple pie", "apple-pie")
        name("bramley apple crumble", "apple-crumble")
        name("rhubarb crumble, rhubarb and custard crumble", "rhubarb-crumble")
        name("all butter mince pie", "mince-pie")
        name("lemon cheesecake, strawberry cheesecake, salted caramel cheesecake, vanilla cheesecake", "cheesecake")
        name("strawberry trifle, raspberry trifle, chocolate trifle", "trifle")
        name("syrup sponge pudding, syrup sponge", "sticky-toffee-or-sponge-pudding")
        name("macaron, french macaron", "macarons")
        name("madeleine", "madeleine")
        name("clotted cream fudge, salted caramel fudge, vanilla fudge", "fudge-homemade")
        name("midget gem", "fruit-gums-jellies")
        name("chocolate easter egg", "easter-egg")
        name("chocolate covered raisin, milk chocolate raisin", "chocolate-raisins")
        name("chocolate covered peanut, milk chocolate peanut", "chocolate-peanuts")
        name("smooth almond butter, crunchy almond butter", "almond-butter")
        name("tarte au citron, lemon tart", "lemon-tart")
        name("sensations, walkers sensations, sweet chilli sensations, thai sweet chilli sensations", "off:5000328204048")
        name("gingerbread biscuit", "gingerbread-homemade")
        name("mini sausage roll, pork sausage roll", "sausage-roll")
        name("blanched hazelnut, roasted hazelnut", "hazelnuts-kernel-only")
        name("roasted almond, salted almond, roasted and salted almond", "roasted-almonds-salted")
        name("pecan half", "pecan-nuts-kernel-only")
        name("chestnut, whole chestnut, roasted chestnut", "chestnuts-kernel-only")
        name("pistachio cream, pistachio spread, pistachio butter", "pistachio-spread")
        name("mandarin segment, tinned mandarin", "mandarin-oranges-canned-in-juice-whole-contents")
        name("black seedless grape, red seedless grape", "grapes-red")
        name("melon medley", "melon")
        name("pretzel, salted pretzel", "pretzels")
        name("hand cooked crisp, sea salt crisp, sweet chilli crisp, sea salt and cider vinegar crisp", "potato-crisps")
        name("toffee popcorn, caramel popcorn, salted caramel popcorn", "toffee-popcorn")
        name("corn cake", "corn-cakes")
        name("mini breadstick, grissini", "breadsticks-plain")
        name("multigrain cracker", "cream-crackers")
        name("mini cheddar, cheddar biscuit", "mini-cheddars")
        name("malted milk, malted milk biscuit", "malted-milk-biscuits")
        name("nice biscuit", "nice-biscuits")
        name("garibaldi, garibaldi biscuit", "garibaldi-biscuits")
        name("rich tea, rich tea biscuit", "rich-tea-biscuits")
        name("ginger biscuit, stem ginger cookie", "ginger-nuts")
        name("speculoos, speculoos biscuit", "caramelised-biscuits")
        name("sponge finger, lady finger, boudoir biscuit", "sponge-fingers")
        name("chocolate chunk cookie, white chocolate and raspberry cookie, raspberry and white chocolate cookie", "chocolate-chip-cookies")
        name("mini brownie bite, brownie bite", "chocolate-brownie")
        name("mini flapjack bite, bakewell flapjack, cherry bakewell flapjack", "flapjack")
        name("rocky road bite, rocky road mini bite", "rocky-road")
        name("caramel shortcake, millionaire shortcake, millionaire's mini bite", "millionaire-s-shortbread")
        name("triple chocolate muffin, chocolate chip muffin", "chocolate-muffin")
        name("lemon loaf, lemon loaf cake", "lemon-drizzle-cake")
        name("stollen slice", "stollen")
        name("classic panettone", "panettone")
        name("new york cheesecake, raspberry cheesecake, chocolate cheesecake, new york vanilla cheesecake", "cheesecake")
        name("lemon meringue, lemon meringue pie", "pie-lemon-meringue-retail")
        name("meringue nest", "meringue-homemade")
        name("yum yum", "yum-yum")
        name("pain aux raisin, pain au raisin, pain au raisins, pain aux raisins, raisin swirl", "pain-aux-raisins")
        name("cream slice", "custard-slice")
        name("apple strudel, strudel", "strudel-fruit-filled-retail-frozen")
        name("cola bottle, fizzy cola bottle", "cola-bottles")
        name("strawberry lace, strawberry pencil", "strawberry-laces")
        name("sherbet lemon", "sherbet-lemons")
        name("mint humbug", "mint-humbugs")
        name("mint imperial", "mint-imperials")
        name("turkish delight, rose turkish delight, rose and lemon turkish delight", "turkish-delight-without-nuts")
        name("dubai chocolate, dubai style chocolate, dubai bar", "dubai-chocolate")
        name("milk chocolate mini roll", "chocolate-mini-roll")
        name("salted caramel dark chocolate, dark mint chocolate", "dark-chocolate")
        name("salted caramel milk chocolate, belgian chocolate, belgian milk chocolate", "milk-chocolate")
        name("chocolate truffle, milk chocolate truffle", "chocolate-truffles")
        name("fruit and nut milk chocolate", "fruit-and-nut-chocolate")
        name("hazelnut milk chocolate", "hazelnut-chocolate")
        name("waffle cone, empty cone", "ice-cream-cone-empty")
        name("cinnamon swirl", "cinnamon-bun")
        name("caramelised biscuit", "caramelised-biscuits")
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
        name("dry roasted peanuts, dry roast peanuts", "peanuts-dry-roasted")
        name("soya chunks, soya mince, dried soya mince, tvp", "soya-mince-dried")
        name("honey roasted cashew nuts", "honey-roasted-cashews")
        name("caramel syrup, hazelnut syrup, vanilla syrup, coffee syrup, gingerbread syrup", "flavoured-syrup")
        name("elderflower cordial, elderflower pressé, elderflower presse", "elderflower-cordial-diluted")
        name("chicken bone broth, beef bone broth", "bone-broth")
        name("square sausage, slice sausage", "lorne-sausage")
        name("bangers and mash, sausages and mash, sausage mash", "sausage-and-mash")
        name("sushi rice, sticky rice, glutinous rice", "arborio-rice")
        name("lasagne sheets", "lasagne-sheets")
        name("pine nuts, pine kernels", "pine-nuts-kernel-only")
        name("macadamia nuts, macadamias", "macadamia-nuts-salted")
        name("fruit and nut mix, fruit nut mix", "trail-mix")
        name("beansprouts, bean sprouts", "beansprouts-mung")
        name("buckwheat", "buckwheat-groats")
        name("basil", "basil-fresh")
        name("thyme", "thyme-fresh")
        name("mixed herbs", "mixed-herbs-dried")
        name("bay leaf, bay leaves", "bay-leaf-dried")
        name("cacao, cacao powder", "cocoa-powder")
        name("icing sugar", "sugar-icing")
        name("corn flour", "cornflour")
        name("italian tomato puree, double concentrated tomato puree", "tomato-puree")
        name("drinking chocolate", "hot-chocolate drinking-chocolate-powder")
        name("drinking chocolate powder, hot chocolate powder", "drinking-chocolate-powder")
        name("dried pineapple", "pineapple-dried")
        name("fruit cocktail", "fruit-cocktail-canned-in-juice-whole-contents")
        name("pomegranate juice", "pomegranate-juice-drink")
        name("potato gnocchi", "gnocchi")
        name("ginger paste", "ginger-fresh")
        name("chia seeds", "chia-seeds")
        name("pumpkin seeds", "pumpkin-seeds")
        name("porridge oats", "porridge-oats")
        name("canadian maple syrup", "maple-syrup")
        name("chilli oil, chilli infused olive oil, garlic oil", "olive-oil")
        name("bacon rashers", "back-bacon")
        name("beef biltong", "biltong")
        name("brussels pate, smooth brussels pate, ardennes pate, coarse pate", "liver-pate")
        name("swedish meatballs, swedish style meatballs", "pork-meatballs beef-meatballs")
        name("scotch beef meatballs", "beef-meatballs")
        name("lean pork mince", "pork-mince")
        name("lean pork sausages", "pork-sausages")
        name("hot smoked salmon", "smoked-salmon")
        name("king prawn cocktail, seafood cocktail", "prawn-cocktail")
        name("cocktail sausage roll, mini sausage roll", "sausage-roll")
        name("cheese and onion roll", "cheese-and-onion-rolls-pastry-retail")
        name("satay chicken skewers, chicken satay skewers, chicken satay", "chicken-satay-takeaway")
        name("duck spring roll, mini duck spring roll, mini spring roll, vegetable spring roll", "spring-roll")
        name("mushroom stir fry", "vegetable-stir-fry")
        name("jersey royals, jersey royal potatoes, new potatoes in water", "new-potatoes")
        name("plain poppadoms", "poppadom-fried")
        name("mulligatawny, mulligatawny soup", "soup-mulligatawny-homemade")
        name("gazpacho", "soup-gazpacho-homemade")
        name("creme caramel", "creme-caramel-retail")
        name("black forest gateau", "gateau-chocolate-based-frozen")
        name("caramel ice cream", "salted-caramel-ice-cream")
        name("madagascan vanilla ice cream", "vanilla-ice-cream")
        name("madagascan vanilla custard", "custard")
        name("white chocolate chip cookie, double chocolate cookie", "chocolate-chip-cookies")
        name("all butter shortbread biscuit, butter biscuit", "shortbread")
        name("sultana scone, all butter sultana scone", "scone-fruit")
        name("biscuits for cheese, savoury biscuits", "cream-crackers")
        name("grissini, grissini breadsticks, bread sticks", "breadsticks-plain")
        name("rosemary crackers", "sea-salt-crackers")
        name("bircher muesli, bircher", "overnight-oats")
        name("coconut drink", "coconut-milk")
        name("barista oat", "oat-milk")
        name("micellar casein, casein", "protein-powder")
        name("lighter than light mayonnaise", "mayonnaise-reduced-fat")
        name("sour cream and chive, sour cream and chive dip, sour cream chive", "sour-cream-and-chive-dip")
        name("seeded burger bun, seeded brioche burger bun", "brioche-bun")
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
        name("fried chicken sandwich, crispy chicken sandwich, southern fried chicken sandwich, spicy chicken sandwich", "chicken-burger-takeaway")
        name("takeaway curry, curry takeaway", "chicken-curry chicken-tikka-masala chicken-korma vegetable-curry")
        name("steak and ale pie, beef and ale pie, beef pie", "steak-pie")
        name("calamari, salt and pepper squid, fried squid, calamari ring", "calamari-coated-in-batter squid")
        name("garlic mushroom", "garlic-mushrooms-not-coated-homemade")
        name("shackburger, shack burger", "cheeseburger-homemade-or-pub cheeseburger-takeaway")
        for (filling in listOf("chicken", "beef", "pork", "steak", "lamb", "carnitas", "barbacoa", "fried chicken", "crunchy", "soft", "hard shell")) {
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
        name("poutine", "poutine")
        name("laksa, prawn laksa, chicken laksa, seafood laksa", "laksa")
        name("bulgogi, beef bulgogi, bulgogi beef", "beef-bulgogi")
        name("huevos rancheros", "huevos-rancheros")
        name("summer roll, vietnamese summer roll, prawn summer roll, rice paper roll, vietnamese roll", "summer-roll")
        name("banh mi, pork banh mi, chicken banh mi, tofu banh mi", "banh-mi")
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
        name("smashed avocado on sourdough, avocado on sourdough, smashed avo on sourdough, avocado toast on sourdough, avocado on sourdough toast, avocado toast, avocado on toast, smashed avocado, smashed avocado on toast, avo toast, avo on toast", "avocado-on-toast")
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
        name("tortilla de patatas, tortilla espanola, spanish tortilla", "spanish-omelette")
        name("fried bread, fried slice, bread fried", "bread-white-sliced")
        name("crusty bread, crusty white bread, french bread", "baguette")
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
        name("beef stew and dumplings, stew and dumplings, beef casserole and dumplings", "stew-beef-with-dumplings-homemade")
        name("corned beef hash", "corned-beef-hash-homemade")
        name("kedgeree", "kedgeree-homemade")
        name("liver and onions", "liver-and-onions-homemade")
        name("liver and bacon", "liver-and-bacon-homemade")
        name("mushroom risotto, cheese risotto, seafood risotto, prawn risotto", "risotto")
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
        name("beef lasagne", "lasagne")
        name("margherita, margherita pizza, cheese and tomato pizza", "pizza-cheese-and-tomato")
        name("stuffed crust, stuffed crust pizza, stuffed crust margherita, cheese stuffed crust, cheesy crust pizza", "pizza-cheese-and-tomato")
        name("stuffed crust pepperoni, pepperoni stuffed crust, stuffed crust meat feast", "pizza-pepperoni-or-meat")
        name("meat feast, meat feast pizza, bbq chicken pizza, pepperoni pizza", "pizza-pepperoni-or-meat")
        name("cheese and garlic pizza bread, garlic pizza bread", "garlic-bread")
        name("steak and ale pie", "steak-pie")
        name("chicken and gravy pie, chicken and bacon pie, chicken bacon and leek pie, chicken and leek pie", "chicken-pie")
        name("crustless quiche lorraine", "quiche-lorraine")
        name("chicken tikka slice, chicken and mushroom slice", "chicken-turkey-pasties-slices-puff-pastry")
        name("vegetable spring roll", "spring-roll")
        name("chicken samosa, chicken tikka samosa", "meat-samosas-takeaway")
        name("southern fried chicken wrap, chicken tikka wrap, sweet chilli chicken wrap", "chicken-wrap")
        name("chicken and stuffing sandwich", "turkey-and-stuffing-sandwich")
        name("chicken and sweetcorn sandwich", "chicken-mayonnaise-sandwich-white-bread")
        name("chicken and bacon pasta, chicken arrabbiata, bbq chicken pasta", "chicken-pasta")
        name("chicken and bacon pasta bake", "pasta-bake")
        name("cheese and tomato pasta", "pasta-with-tomato-sauce")
        name("chicken and mushroom risotto", "risotto")
        name("chicken and chorizo paella", "paella")
        name("lamb moussaka", "moussaka")
        name("meat free burger, plant based burger", "meat-free-burger")
        name("meat free mince, vegan mince, veggie mince, soya mince", "meat-free-mince")
        name("beef lasagna, lasagna beef", "lasagne")
        name("spaghetti and meatballs", "spaghetti-and-meatballs")
        name("garlic chicken kiev, garlic and herb chicken kiev", "chicken-kiev")
        name("king prawn linguine", "prawn-linguine")
        name("prawn mayo, prawn mayo sandwich", "prawn-mayonnaise-sandwich")
        name("cheese and onion bake, cheese and onion slice", "cheese-and-onion-bake")
        name("egg mayonnaise, egg mayo, egg mayo filler", "egg-mayonnaise-filling")
        name("steak and gravy pie", "steak-pie")
        name("chicken and vegetable pie", "chicken-pie")
        name("fisherman's pie", "fish-pie")
        name("lamb hotpot, lamb hot pot, beef hotpot, beef hot pot, minced beef hotpot", "lancashire-hotpot-homemade")
        name("chicken tikka biryani", "chicken-biryani")
        name("chicken carbonara", "spaghetti-carbonara")
        name("chicken arrabiata, chicken pesto pasta", "chicken-pasta")
        name("tomato and basil pasta", "pasta-with-tomato-sauce")
        name("sausage pasta bake, carbonara pasta bake, tomato and mozzarella pasta bake", "pasta-bake")
        name("four cheese macaroni", "macaroni-cheese")
        name("four cheese tortellini, cheese and ham tortellini, chicken and bacon tortellini, four cheese tortelloni, cheese and ham tortelloni, chicken and bacon tortelloni", "pasta-egg-fresh-filled-with-cheese-only")
        name("hunters chicken breast", "hunter-s-chicken")
        name("chicken and prawn paella", "paella")
        name("stonebaked pepperoni pizza, deep pan pepperoni pizza, pizza pepperoni, double pepperoni pizza", "pizza-pepperoni-or-meat")
        name("quattro formaggi", "four-cheese-pizza")
        name("moroccan houmous, moroccan style houmous", "houmous")
        name("singapore noodles, singapore style noodles", "singapore-noodles")
        name("cheese and onion sandwich", "cheese-sandwich-buttered-white-bread")
        name("creamy chicken soup", "chicken-soup-cream-of")
        name("piri piri chicken wrap, cajun chicken wrap", "chicken-wrap")
    }

    /** In a recipe a chilli isn't a bowl of it, and lamb hasn't been roasted. */
    private val ingredients = FoodsByName {
        name("steak mince, lean beef mince, lean mince, lean minced beef, lean ground beef", "beef-mince-lean-5-fat beef-mince-12-fat")
        name("standard beef mince", "beef-mince-standard")
        name("lamb cutlet", "lamb-best-end-neck-cutlets-lean-and-fat lamb-chops-loin")
        name("lamb, diced lamb, lamb shoulder, shoulder of lamb, lamb neck, stewing lamb, lamb leg, leg of lamb", "lamb-stewing-lean-and-fat lamb-shoulder-lean-and-fat lamb-mince")
        name("beef, diced beef, stewing beef, stewing steak, braising beef, braising steak, chuck steak, beef chuck, beef shin", "stewing-beef-lean beef-braising-steak-lean-and-fat")
        name("pork, diced pork", "pork-diced-lean-and-fat pork-fillet pork-loin-steak-lean")
        name("pork shoulder, shoulder of pork", "pork-shoulder-joint-collar-lean-and-fat")
        name("chicken, diced chicken, chicken fillet, chicken breast fillet", "chicken-breast-skinless chicken-thighs-skinless")
        name("chicken thigh fillet, skinless chicken thigh, boneless chicken thigh, chicken thigh", "chicken-thighs-skinless chicken-thighs-with-skin")
        name("chicken wing", "chicken-wing-quarter-meat-and-skin")
        name("duck, whole duck", "duck-meat-fat-and-skin")
        name("whole chicken", "whole-roast-chicken-with-skin roast-chicken-meat-only")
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
        name("ramen noodle", "egg-noodles")
        name("puy lentil, french lentil, beluga lentil", "green-lentils")
        name("turnip", "turnip-flesh-only")
        name("glucose syrup, liquid glucose", "glucose-liquid-bp")
        name("instant coffee, instant coffee granule, instant coffee powder, instant espresso powder, espresso powder, coffee granule", "coffee-powder-instant")
    }

    fun likeliestKeys(words: List<String>): List<String> =
        foods.called(words).ifEmpty { CoffeeShop.likeliestKeys(words) }.ifEmpty { withoutPraise(words)?.let(::likeliestKeysOfPlainFood).orEmpty() }

    /** "British chicken breast fillets" and "dry cured ham" are eaten like any others. */
    private fun withoutPraise(words: List<String>): List<String>? =
        words.joinToString(" ").replace(praise, " ").split(' ').filter { it.isNotEmpty() }.takeIf { it.isNotEmpty() && it != words }

    private fun likeliestKeysOfPlainFood(words: List<String>): List<String> =
        foods.called(words).ifEmpty { listOfNotNull(MostEaten.called(words)?.key) }

    private val praise = Regex("\\b(british|scottish|organic|free range|fair ?trade|aberdeen angus|dry cured|thick cut|wafer thin|finely sliced|sliced|boneless|unwaxed|fresh|classic|pure)\\b")

    /** Whether "and" or "with" belongs to the name, as in "lemon and ginger tea", and doesn't join two foods. */
    fun isNameWithAnd(words: List<String>): Boolean = foods.isNameWithAnd(words) || CoffeeShop.isNameWithAnd(words)

    /** What most people order, for someone who typed only the name of a chain. */
    fun knownFor(words: List<String>): List<String> = chains.called(words)

    private val chains = FoodsByName {
        fun chain(names: String, slug: String, foods: String) = name(names, foods.split(' ').joinToString(" ") { "${Food.MENU}$slug-$it" })
        chain("greggs", "greggs", "sausage-roll steak-bake vegan-sausage-roll chicken-bake cheese-onion-bake pepperoni-pizza-slice")
        chain("mcdonalds, mcdonald's, maccies", "mcdonalds", "big-mac fries chicken-mcnuggets cheeseburger mcchicken-sandwich sausage-egg-mcmuffin")
        chain("kfc", "kfc", "original-recipe-chicken-thigh fries fillet-burger zinger-burger popcorn-chicken mini-fillet")
        chain("burger king", "burger-king", "whopper regular-fries chicken-royale double-whopper")
        chain("nandos, nando's", "nandos", "quarter-chicken half-chicken chips chicken-butterfly grilled-chicken-wrap")
        chain("subway", "subway", "meatball-marinara-pork-beef-sub tuna-mayo-sub ham-sub philly-steak-sub")
        chain("dominos, domino's", "dominos", "pepperoni-passion-pizza american-hot-pizza hawaiian-pizza garlic-pizza-bread garlic-and-herb-dip")
        chain("papa johns, papa john's", "papa-johns", "double-pepperoni-pizza cheese-tomato-pizza american-hot-pizza hawaiian-pizza")
        chain("pizza hut", "pizza-hut", "pepperoni-feast-pizza margherita-pizza garlic-bread")
        chain("pizza express", "pizza-express", "american-pizza margherita-pizza")
        chain("wagamama, wagamamas", "wagamama", "chicken-katsu-curry chicken-prawn-pad-thai chicken-gyoza")
        chain("pret, pret a manger", "pret", "ham-cheese-toastie tuna-melt-toastie avo-herb-wrap porridge almond-croissant")
        chain("leon", "leon", "chargrilled-chicken-burger baked-fries aioli-chicken-box fish-finger-wrap bacon-egg-muffin")
        name("costa", "latte-or-cappuccino flat-white hot-chocolate ${Food.MENU}costa-ham-cheese-toastie ${Food.MENU}costa-all-butter-croissant")
        name("starbucks", "latte-or-cappuccino flat-white hot-chocolate frapp ${Food.MENU}starbucks-butter-croissant")
    }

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
    private val placeAndMore = Regex("^(?:an? )?(?:$CHAINS|$SHOPS) and ", RegexOption.IGNORE_CASE)
    private val placeAtTheStart = Regex("^(?:$CHAINS|$SHOPS) ")

    fun isPlace(name: String): Boolean = place.matches(name)

    /** "Subway and a coke" has eaten something from there, while "Subway, a coke" only says where the coke is from. */
    fun beginsWithPlaceAsFood(text: String): Boolean = placeAndMore.containsMatchIn(text)

    /** @return the food in "KFC bucket for one", or null if [name] doesn't start with a place. */
    fun withoutPlace(name: String): String? = name.replace(placeAtTheStart, "").takeIf { it != name }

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

    private const val GINS = "gordon'?s|beefeater|bombay sapphire|tanqueray|hendrick'?s"
    private const val MIXED_WITH_COKE = "jack daniel'?s?|jd|jim beam|captain morgan'?s?|bacardi|havana club|kraken|malibu|southern comfort|smirnoff|absolut"

    private const val MIXER = "(?:diet )?(?:coke|cola|pepsi|lemonade)(?: zero)?|ginger ale|(?:orange|cranberry|pineapple) juice"
    private const val SEVERAL = "[2-9]|two|three|four|five|six|a few|a couple of"

    private const val SAUCED =
        "(?:sirloin |rump |fillet |ribeye )?steaks?|(?:chicken|beef|pork|lamb|duck|gammon|turkey|salmon|cod|haddock|sea ?bass|plaice)(?: (?:breast|thigh|fillet|steak|chop|loin|leg|shank|belly)s?)?|" +
            "roast (?:$MEATS)|ham|fish|scampi|fish ?cakes?|pasta|gnocchi|vegetables"
    private const val SAUCES = "peppercorn|pepper|diane|mushroom|tartare?|horseradish|apple|plum|parsley|cheese|white wine|red wine|hollandaise|b[eé]arnaise|cranberry|mint|bread|hoisin"

    private const val SPREAD = "(marmite|vegemite|banana|honey|cucumber|tomato|marmalade|lemon curd|nutella|chocolate spread|lettuce|beetroot|sandwich spread|p[aâ]t[eé])"

    private const val KINDS_OF_OIL = "(?:cooking|low|calorie|light|olive|sunflower|rapeseed|vegetable|coconut|avocado)"

    internal const val OMELETTE = "((?:(?:cheese|ham|bacon|mushroom|onion|tomato|spinach|plain|and|&) )*omelet(?:te)?s?)"
    private const val PIZZAS = "margh?[ae]rita|pepperoni|hawaiian|meat feast|four cheese|veggie supreme"
    private const val MEALS = "(?:breakfast|brekkie|brunch|lunch|dinner|tea|supper|snacks?|dessert|pudding|elevenses)"
    private const val COOKED = "fried|boiled|poached|scrambled|grilled|baked|raw|roasted"
    private const val FILLINGS = "(?:ham|cheese|cheddar|tuna|chicken|egg|bacon|turkey|beef|salmon|prawns?|houmous|hummus|falafel|halloumi|sausages?)"
    private const val START_OF_FOOD = "(?<=^|, |\\b(?:and|an?|my|the|with|had|\\d|two|three) )"
    private const val AND = "(?:(?:and|&|n|'n'?) )"

    private const val WITH_SKIN = "with (?:(?:the|its|their) )?(?:crispy )?skins?(?: (?:left )?on)?"

    private const val STIRRED = "(?:(?:mixed|stirred|shaken|blended|dissolved|whisked|dipped|dunked)(?: up| together)?)"
    private const val MEASURED =
        "(?:\\d+(?:\\.\\d+)? ?(?:ml|g|grams?|l|litres?|tbsps?|tsps?|tablespoons?|teaspoons?|cups?|pints?)|(?:an?|one) (?:(?:small|large|big) )?(?:glass|mug|cup|pint|tablespoon|teaspoon|tbsp|tsp)|half a pint)"
    private const val VESSEL = "(?:can|tin|bottle|glass|cup|mug|carton|bowl|jar|pot|pan)"
    private const val BUTTERED = "toast|bread|rolls?|baps?|barms?|cobs?|buns?|baguettes?|bagels?|crumpets?|muffins?|scones?|teacakes?|pikelets?|potato(?:es)?|corn(?: on the cob)?|peas|noodles|rice|pasta|cabbage|leeks"

    private val dishesInFull = listOf(
        // Each with its own weight, so that 300 ml milk doesn't become 300 g whey.
        Regex("(?<!\\b(?:fried|cooked|roasted|baked|browned|poached|scrambled|boiled|grilled|sliced|cut))(?<=[a-z]),?(?: $STIRRED)? (?:in|into) (?=$MEASURED (?:of )?(?!$VESSEL\\b)[a-z])") to ", ",
        Regex("(?<=[a-z]),? $STIRRED with (?=$MEASURED (?:of )?[a-z])") to ", ",
        Regex("\\b$STIRRED (?:in|into|with) (?=(?:[a-z-]+ ){0,2}(?:milk|water|yogh?urt|juice)\\b)") to "with ",
        Regex(",? (?:cut|sliced) (?:in|into) (?:\\d+|two|three|four|six|eight) (?:slices|pieces|wedges)\\b") to "",
        Regex(" (?:dipped|dunked|smothered|drenched) (?:in|into|with) ") to " with ",
        Regex("\\b(strawberries|raspberries|berries|pancakes?|waffles?|french toast) in (?=(?:[a-z]+ )?(?:cream|syrup|custard|chocolate|honey|yogh?urt)\\b)") to "$1 with ",
        Regex("\\b(\\d|an?|one|two|three|four) sugars? in (?:(?:my|the|a|an|each) )?(tea|coffee)\\b") to "$2 with $1 sugar",
        Regex("\\b(pasta|spaghetti|penne|fusilli|macaroni|noodles)(,| with| and) ($MEASURED (?:of )?)tomato sauce\\b") to "$1$2 $3tomato pasta sauce",
        Regex("^(?:an? )?(?:$SHOPS) (?=ready[- ]meal)") to "",
        Regex("(?<=[a-z]{3})(?<!\\blasagn[ea]|\\b(?:and|with|the|one|microwave|frozen)) ready[- ]meals?\\b") to "",
        Regex("\\bbuttered ((?:[a-z-]+ )?(?:$BUTTERED))\\b") to "$1 with butter",
        Regex("\\bcinema popcorn,? (small|medium|large),? (sweet|salted)\\b") to "$1 $2 popcorn at the cinema",
        Regex("\\bveggies\\b") to "vegetables",
        Regex("\\bcocktail sausage roll") to "mini sausage roll",
        Regex("\\b(tea|coffee),? (?:with |and )?(?:an? |some |just an? )?(?:splash|dash|drop)(?: of)? milk\\b") to "$1 with milk",
        Regex(" (?:with|in) (?:an? |some )?creamy sauce\\b") to ", white sauce",
        Regex("\\b(vodka|gin|$GINS)s?(?:,? (?:and |with )?(?:fresh )?(?:lime|sodas?(?: water)?)\\b){1,2}") to "$1",
        Regex("\\b2 ([a-z]+s|slices of toast),? (?:one|1) ($COOKED) (?:and )?(?:one|1) ($COOKED)\\b|\\btwo ([a-z]+s),? one ($COOKED) (?:and )?one ($COOKED)\\b") to "1 $2$5 $1$4, 1 $3$6 $1$4",
        Regex("$ONE(?:sandwich|sarnie|butty) (?:with|of) ($FILLINGS(?: (?:and|&) $FILLINGS)?)$") to "$1 sandwich",
        Regex("$ONE(?:sandwich|sarnie|butty) (?:with|of) (?=$FILLINGS\\b)") to "2 slices of bread, ",
        Regex("(?<=slices of bread, )([a-z]+) ([a-z]+) (?=(?:and |with )?(?:lettuce|tomato|salad)\\b)") to "$1, $2, ",
        Regex("$ONE(?:tortilla )?wrap (?:with|of) (?=$FILLINGS\\b)") to "tortilla wrap, ",
        Regex("\\bmilk and (?=(?:banana|strawberr|chocolate|cookie|honey))") to "milk, ",
        Regex("(?<=[a-z]{4}|\\d)(?<!\\bapprox)\\.\\s+(?=[a-z\\d])") to ", ",
        Regex("(?<=^|[,;] |\\n)$MEALS ?(?::|-(?= )) *") to "",
        Regex("\\bcheeky (?=\\w)") to "",
        Regex("\\bporridge,? (?:made )?(?:with |from |using )?\\(?(\\d+ ?g) (?:of )?(?:porridge |rolled )?oats\\b\\)?") to "$1 porridge oats",
        Regex("\\bporridge (?:made )?with ((?:[a-z-]+ )?(?:milk|water)),? (?:and )?\\(?(\\d+ ?g) (?:of )?(?:porridge |rolled )?oats\\b\\)?") to "$2 porridge oats with $1",
        Regex("\\b(\\d+ ?g) (?:beef )?burger(s?)\\b") to "$1 burger patty",
        Regex("\\b\\d+ ?% (?:fat )?(?=(?:turkey|lamb) (?:breast |thigh )?mince\\b)") to "",
        Regex("\\b(?:(?:normal|regular) )?(teas?|coffees?),? (?:with no|without(?: any)?|no) milk\\b") to "black $1",
        Regex("\\b(tortellini|tortelloni|ravioli|gnocchi) (?:in|with|and) (?:an? |some )?tomato sauce\\b") to "$1, tomato pasta sauce",
        Regex("\\bmozzarella ball(s?)\\b") to "ball$1 of mozzarella",
        Regex("\\b(tin|can)(s?) of (?=(?:salmon|crab)\\b)") to "$1$2 of tinned ",
        Regex("\\b(jacket(?: potato)? [^,]+) (small|medium|large)$") to "$2 $1",
        // A sauce of its own, unlike that of meatballs in tomato sauce.
        Regex("\\b($SAUCED),? (?:in|with|and) (?:an? |the |some )?(?:(?:creamy|homemade|thick|rich) )?($SAUCES) sauce$NOT_PART_OF_A_NAME") to "$1, $2 sauce",
        Regex("(?<=\\b(?:chips|fries) )(?:scraps|batter bits)\\b") to "",
        Regex("\\b(chicken (?:breast|thigh)s?(?: fillets?)?|roast(?:ed)? chicken),? \\(?(?:$WITH_SKIN\\b|skin[- ]on\\b)\\)?") to "skin-on $1",
        Regex("\\bskin on (?=chicken (?:breast|thigh))") to "skin-on ",
        Regex(",? \\(?(?:$WITH_SKIN|(?:without|no) (?:the )?skin|skins? (?:off|removed))\\b\\)?") to "",
        Regex("\\b$OMELETTE,? \\(?(\\d|two|three|four) eggs?\\b\\)?") to "$2 egg $1",
        Regex("\\bscrambled eggs?,? (?:(?:made )?(?:with|from|of|using) )?\\(?(\\d|two|three|four) eggs?\\b\\)?") to "$1 scrambled eggs",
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
        Regex("\\bbelly pork\\b") to "pork belly",
        Regex("(?<=^|, |\\b(?:and|with) )pickles\\b(?=$|,| and )") to "gherkins",
        Regex("\\bsqueeze of (?:fresh )?(lemon|lime)\\b(?: juice\\b)?") to "teaspoon of $1 juice",
        Regex("\\b(?:share|sharing|sharer|family)(?:[- ]size)?(?: size)? (?=bags?\\b)") to "sharing ",
        Regex("\\b(?:1|one)[- ]?cal(?:orie)?s? (?:[a-z]+ ){0,3}?(?:oil sprays?|sprays?|oil)(?: oil)?\\b") to "cooking spray",
        Regex("\\bfry ?light (?:$KINDS_OF_OIL )*(?:oil )?(?:cooking )?spray\\b") to "frylight",
        Regex("\\bspray(s?) (?:of )?(?:$KINDS_OF_OIL )*(?:fry ?light|oil|cooking spray|spray)\\b") to "cooking spray$1",
        Regex("\\b(?:squirty|spray) cream\\b|\\bcream spray\\b") to "squirty cream",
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
        Regex("\\b(?:moules? $AND?frites|mussels $AND?(?:fries|frites))\\b") to "mussels in white wine sauce, fries",
        Regex("\\bcheese (?:and|&|n|'n'?) (?:biscuits|crackers)\\b") to "cheese, crackers",
        Regex("\\bcookies (?:and|&|n|'n'?) cream\\b") to "cookies cream",
        Regex("\\bspaghetti (?:(?:and|&|with) )?meatballs\\b") to "spaghetti, meatballs",
        Regex("\\b(?:sweet ?)?corn on the cobs?\\b") to "corn cob",
        Regex("\\b(?:toasted|grilled) (ham (?:and|&) cheese|cheese (?:and|&) ham|tuna (?:and|&) cheese) (?:sandwich|sarnie)") to "$1 toastie",
        Regex("$START_OF_FOOD(?:bbq|barbecue|barbeque)(?:'?d)? (?=(?:(?:$MEATS|sirloin|rump|fillet|ribeye|halloumi|king) )*(?:$PUT_ON_A_BARBECUE)(?=$|,| and | with ))") to "barbecued ",
        Regex("\\bdippy (?=eggs?\\b)") to "boiled ",
        Regex("\\bburger,? (?:but )?(?:with )?(?:no|without)(?: an?| the)? bun\\b") to "burger patty",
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
        Regex("\\bg ?(?:&|and|n) ?t(s?)\\b") to "gin and tonic$1",
        Regex("\\b($SEVERAL) ((?:(?:single|double|large) )?)(gin|vodka|$GINS)s?(?: gin)? $AND?((?:slimline |diet )?tonic)(?: water)?s?\\b") to "$1 $2$3, $1 150ml $4 water",
        Regex("\\b($SEVERAL) ((?:(?:single|double|large) )?)(vodka|rum|whisky|bourbon|$MIXED_WITH_COKE)s?(?: (?:vodka|rum|whiske?y))? $AND?($MIXER)s?\\b") to "$1 $2$3, $1 150ml $4",
        Regex("\\b(gin|vodka|$GINS)(?: gin)? $AND((?:slimline |diet )?tonic)(?: water)?\\b") to "$1, 150ml $2 water",
        Regex("\\b(vodka|rum|whisky|bourbon|$MIXED_WITH_COKE)(?: (?:vodka|rum|whiske?y))? $AND?($MIXER)\\b") to "$1, 150ml $2",
        Regex("\\bmac (and|&|n|'n'?) cheese\\b") to "macaroni cheese",
        Regex("\\bpb ?(&|and) ?j\\b") to "peanut butter, jam",
        Regex("\\bchips (?:and|&|n|with|in) (curry sauce|gravy)\\b") to "chip shop chips, $1",
        Regex("\\bitalian b\\.?m\\.?t\\b") to "classic bmt",
        Regex("\\b(subway|footlong|(?:6|six)[- ]inch)\\b([^,]*?) chicken teriyaki\\b") to "$1$2 legendary teriyaki",
        Regex("(?<=\\d) ?(?:\"|”|″|'')(?=[ ,]|$)") to " inch",
        Regex("\\bfoot long\\b") to "footlong",
        Regex("\\b(\\d+[- ]?inch (?:$PIZZAS))(?! pizza)\\b") to "$1 pizza",
        Regex("\\b(domino'?s|papa john'?s|pizza hut) ($PIZZAS)(?= *(?:$|[,;.\\n]|(?:and|with) ))") to "$1 $2 pizza",
        Regex("\\b(pizza|$PIZZAS),? \\(?1\\d[- ]?inch(?:es)?\\b\\)?") to "$1 large",
        Regex("\\b(pizza|$PIZZAS),? \\(?[6-9][- ]?inch(?:es)?\\b\\)?") to "$1 small",
        Regex("\\b(subway[^,]*?|subs?),? (?:6|six)[- ]inch\\b") to "$1",
        Regex("\\b1\\d[- ]?inch (?=[^,]*\\bpizza)") to "large ",
        Regex("\\b[6-9][- ]?inch (?=[^,]*\\bpizza)") to "small ",
        Regex("\\b(?:6|six)[- ]inch (?:subway )?") to "subway ",
        Regex("$ONE(?:(?:$SHOPS) )?meal deal(?: (?:with|of)|:| -| (?=(?!(?:and|plus|for|from|at|then)\\b)\\w))") to "",
        Regex("$LISTED_DINNER (?=(?:$MEATS)(?:,| and |$))") to "roast ",
        Regex(LISTED_DINNER) to "",
        Regex("$ONE(?:$CHRISTMAS_DINNER|$SUNDAY_ROAST) (?:with|of) (?:roast )?($MEATS)\\b") to "roast $1 dinner",
    )

    private val mealsAsMostPeopleHaveThem = listOf(
        Regex("^(?:(?:an?|the) )?roast$") to "roast dinner",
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
        Regex("${ONE}mezz?e(?: (?:platter|plate|board|selection))?$NOT_PART_OF_A_NAME") to "houmous, pitta bread, 3 falafel, olives, feta",
        Regex("${ONE}ploughman'?s(?: (?:lunch|platter|board|salad))?$NOT_PART_OF_A_NAME") to "60g cheddar, 2 slices of ham, 100g baguette, butter, 30g pickle, pickled onion, apple, side salad",
        Regex("^(?:an? indian|(?:an? )?indian takeaway)$") to "chicken tikka masala, pilau rice, half a naan",
        Regex("^(?:an? chinese|(?:an? )?chinese takeaway)$") to "sweet and sour chicken, egg fried rice, prawn crackers",
        Regex("\\b(?:eggy bread|french toast)\\b") to "white bread, egg, butter",
        Regex("$ONE(?:piece|bit) of fruit\\b") to "apple",
        Regex("$ONE(?:(?:cornish|devon|devonshire) )?cream tea$NOT_PART_OF_A_NAME") to "2 scones, 40g jam, 60g clotted cream, tea with milk",
        Regex("$ONE(?:afternoon|high) tea$NOT_PART_OF_A_NAME(?! with)") to "egg mayonnaise sandwich, scone, 20g jam, 30g clotted cream, slice of victoria sponge, macaron, tea with milk",
        Regex("$ONE(?:charcuterie|meat|antipasti|antipasto)(?: (?:board|platter|sharing board|plate))$NOT_PART_OF_A_NAME") to "salami, parma ham, cheese, 60g baguette, olives",
        Regex("(?<![\\d/] |\\b(?:two|three|half a|and|with) )$ONE$SPREAD (?:sandwich|sarnie|butty)$NOT_PART_OF_A_NAME") to "2 slices of bread, butter, $1",
        Regex("\\b(?:2|two) $SPREAD (?:sandwiches|sarnies|butties)$NOT_PART_OF_A_NAME") to "4 slices of bread, butter, $1, $1",
        Regex("\\bpieces of fruit\\b") to "apples",
    )

    /** @property isGuess when it lists what is usually on such a plate, and not what was said. */
    data class InFull(val text: String, val isGuess: Boolean)

    /** "Bangers and mash" as the foods it is made of. */
    fun inFull(text: String): InFull {
        fun String.with(replacements: List<Pair<Regex, String>>) = replacements.fold(this) { all, (short, long) -> all.replace(short, long) }
        val asSaid = text.lowercase().with(dishesInFull)
        val all = withPintsOfLager(asSaid.with(mealsAsMostPeopleHaveThem))
        return InFull(all, isGuess = all != asSaid)
    }

    private const val PINTS = "(?:(?:\\d+|an?|one|two|three|four|five|six|a few|(?:a )?couple of|half an?|(?:an? )?half) )?pints?"
    private val onlyPints = Regex(PINTS)
    private val pintsOfNothing = Regex("(^|[,;\\n] ?|\\b(?:and|with|plus|then|had|drank) |& )($PINTS)(?! and a half)(?= *(?:$|[,;.\\n])| (?:and|with|at|after|in|then) )")
    private val drinksByThePint = setOf(FoodKind.Beer, FoodKind.Milk, FoodKind.Water, FoodKind.Juice, FoodKind.Cola, FoodKind.Shake, FoodKind.Plate)

    internal fun isOnlyPints(said: String): Boolean = onlyPints.matches(said)

    /** "A burger and a pint" comes with lager, while "milk, 1 pint" says how much milk. */
    private fun withPintsOfLager(text: String): String = text.replace(pintsOfNothing) { said ->
        val (before, pints) = said.destructured
        val foodBefore = text.substring(0, said.range.first).substringAfterLast(',').trim()
        if (before.isNotEmpty() && before.first() in ",;\n" && FoodKind.of(foodBefore) in drinksByThePint) said.value else "$before$pints of lager"
    }

    val keys: Set<String> get() = foods.keys + ingredients.keys + CoffeeShop.keys
}
