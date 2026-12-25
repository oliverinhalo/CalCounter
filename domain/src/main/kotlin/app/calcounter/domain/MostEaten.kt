package app.calcounter.domain

/** What someone in the UK is most likely typing after the first letters: "chi" is on its way to chicken, not to chimichanga. */
object MostEaten {
    /**
     * The likeliest first among those that begin alike. The food behind a name is what [CommonNames] makes of it, or else the
     * one that is called exactly that, unless its key follows.
     */
    val names: List<Name> = names(
        """
        apple, avocado, almonds, almond milk, apple juice, apple pie, apple crumble, asparagus, apricot, aubergine, ale
        banana, bread, butter, bacon, beans, baked beans, beef mince, broccoli, beer, burger, biscuit, blueberries, bagel, brown rice, brown bread, bacon sandwich, brie, beetroot,
        beef burger, burrito, beef curry, beef stew, brussels sprouts, butternut squash, black coffee, bolognese = spaghetti-bolognese, black pudding, brownie, brioche bun, baguette,
        basmati rice, blackberries, butter chicken, beef sandwich, bran flakes, brown sauce, big mac, boiled egg = egg, baked potato
        chicken breast, coffee, cheese, chips, crisps, chocolate, cereal, cheddar, chicken thigh, carrots, curry, cake, cucumber, coke, coca cola, chicken curry, chicken wrap, cream cheese, croissant,
        cottage cheese, cappuccino, cream, chicken nuggets, chilli con carne, chickpeas, cornflakes, cod, couscous, crumpets, cauliflower, custard, cookie, cottage pie, courgette, celery,
        cashew nuts, cabbage, cherries, chicken tikka masala, chicken korma, chicken soup = chicken-soup-cream-of, chicken sandwich, chicken wings = chicken-wings-barbecued,
        cheese sandwich, cheeseburger, cheese on toast, cheese toastie, cheesecake, chocolate cake, chocolate biscuit, coleslaw, corn on the cob, chorizo, ciabatta, cider, carrot cake,
        corned beef, coconut milk, cherry tomatoes, chicken pie, chicken burger = chicken-burger-takeaway, chicken salad, chicken stir fry, christmas pudding,
        christmas cake = cake-fruit-rich-iced-homemade, crackers
        digestive, diet coke, dark chocolate, doughnut, double cream, duck, dates = dates-dried, doner kebab, dal
        egg, egg fried rice, egg sandwich, egg noodles, edamame, espresso, energy drink, english muffin
        fish fingers, fish, feta, flat white, fried egg = egg, fries, fried rice, full english breakfast = menu:hungry-horse-full-english-breakfast, falafel, flapjack, french fries, fajita,
        fruit salad, fish pie, fish cakes, fried chicken = fried-chicken-takeaway, fruit, fudge, figs
        greek yogurt, grapes, granola, garlic bread, green beans, gammon, gravy, grapefruit = grapefruit-flesh-only, guacamole, gnocchi, ginger nuts, garlic, goats cheese,
        guinness, green tea
        ham, honey, hummus = houmous, houmous, halloumi, hash browns, hot chocolate, ham sandwich, haddock, hot dog, ham and cheese sandwich, hot cross bun, hazelnuts
        ice cream, ice lolly, iced coffee, instant noodles
        jacket potato, jam, jelly, jaffa cake, juice, jerk chicken
        ketchup, kiwi, kebab, kale, kidney beans, kit kat, kefir, king prawns, kimchi
        latte, lettuce, lasagne, lentils = red-lentils, lager, lamb chop, lemonade, lamb mince, lemon, leeks, lentil soup, lamb, lime, lemon curd, liver
        milk, mince, mashed potato, mushrooms, mayonnaise, mango, mozzarella, macaroni cheese, mac and cheese, muesli, mince pie, mixed nuts, meatballs, melon, muffin,
        milkshake = milkshake-thick, mustard, marmite, margarine, maltesers, milk chocolate, mussels, moussaka, mackerel = smoked-mackerel, marmalade, mocha, malt loaf = bread-malt-fruited
        naan, noodles, nuts, nutella, nachos, nectarine, new potatoes
        orange, oats, olive oil, orange juice, omelette, onions, oat milk, olives, onion rings, oven chips, onion bhaji
        pasta, porridge, potato, peanut butter, pizza, peas, prawns, pork chop, pork, pear, protein shake, pepper, pancake, pineapple, peanuts, pork sausages, parmesan, popcorn, peach,
        plum, pitta, pesto = pesto-green, protein bar, pasta sauce, protein powder, pulled pork, poached egg = egg, potato wedges, potato salad, pork belly, pork pie, pasty = cornish-pasty,
        pepperoni pizza = pizza-pepperoni-or-meat, pistachio nuts, prosecco, paneer, pate = liver-pate, pasta bake, parsnips, pot noodle, protein yogurt, pad thai, passion fruit
        quinoa, quiche
        rice, raspberries, roast potatoes = potatoes-white, red wine, roast chicken, roast beef, rump steak = rump-steak-lean, raisins, ribeye steak, rice cakes, rice pudding, risotto,
        rocket, roast lamb, roast pork, ramen, red pepper, red onion, rice krispies, rye bread, rhubarb, radish, ravioli, ratatouille
        sausage, salmon, scrambled egg = scrambled-egg-with-milk, strawberries, sweet potato, steak, spaghetti bolognese, spinach, semi skimmed milk = milk-semi-skimmed, soup, salad,
        spaghetti, sweetcorn, sausage roll, skimmed milk = milk-skimmed, sourdough bread, smoked salmon, stir fry, sugar, sushi, shepherds pie = shepherd-s-pie,
        sirloin steak = sirloin-steak-lean, skyr, spring roll, spring onion, soya milk = soya-milk-sweetened, smoothie, stuffing, satsuma = satsuma-or-clementine, snickers, sea bass,
        samosa, soy sauce, stew, single cream, sunflower seeds, scone = scone-fruit, shortbread, squash, sweets, sweet potato fries, sweet and sour chicken, sausage sandwich,
        sausage casserole, salami, shreddies, special k, soda bread, spam, swede
        toast, tuna, tea, tomatoes, turkey, tofu, tomato soup, tortilla wrap, tuna sandwich, tortilla chips, turkey mince, tomato sauce, twix, tortellini, thai green curry, toastie, taco,
        trifle, teacake, tangerine, trout, tonic water, tartare sauce, tomato pasta sauce, tuna mayo
        udon noodles
        vodka, vanilla ice cream, victoria sponge, veggie burger, vegetarian sausages, vegetable soup, vegetables, vegetable curry, vinegar, venison
        water, weetabix, wine, wholemeal bread, white bread, white rice, wrap, white wine = white-wine-dry, whole milk = milk-whole, watermelon, walnuts, whey protein, waffle, whisky,
        white chocolate, whopper
        yogurt, yorkshire pudding
        """,
    )

    private const val POURED = "ml"
    private const val WEIGHED = "g"
    private const val IN_PART = "half"
    private const val COUNTED = "pieces"

    val byMeasure: Map<String, List<Name>> = mapOf(
        WEIGHED to "chicken breast, white rice, pasta, salmon, potato, beef mince, steak, chips, greek yogurt, strawberries, sweet potato, broccoli, prawns, carrots, cod, peas, turkey mince, oats, blueberries, cheese, butter, almonds, peanut butter, honey, granola, spinach, parmesan",
        POURED to "milk, orange juice, water, oat milk, coke, apple juice, almond milk, squash, red wine, white wine, beer, whole milk, diet coke, soya milk, smoothie, cream",
        COUNTED to "egg, toast, banana, sausage, weetabix, apple, biscuit, fish fingers, crumpets, satsuma, chicken nuggets, pancake, meatballs, rice cakes, potato, bagel, orange, kiwi",
        IN_PART to "avocado, pizza, banana, apple, bagel, baguette, grapefruit, naan, cucumber, pepper, melon, mango",
        "slice" to "toast, bread, pizza, ham, cheese, bacon, cake, garlic bread, salami, wholemeal bread, malt loaf, carrot cake, victoria sponge",
        "rasher" to "bacon",
        "glass" to "milk, orange juice, red wine, white wine, water, apple juice, squash, prosecco, coke, lemonade, smoothie",
        "cup" to "tea, coffee, black coffee, green tea, hot chocolate, rice, oats, soup",
        "mug" to "tea, coffee, hot chocolate, black coffee, green tea, soup",
        "bowl" to "porridge, cornflakes, tomato soup, pasta, rice, granola, muesli, salad, bran flakes, rice krispies, chilli con carne, ice cream, strawberries, vegetable soup",
        "handful" to "almonds, grapes, mixed nuts, crisps, cashew nuts, peanuts, raisins, blueberries, spinach, cherries, popcorn, rocket",
        "pint" to "lager, beer, cider, milk, guinness, ale, coke, lemonade",
        "tablespoon" to "olive oil, mayonnaise, peanut butter, ketchup, honey, jam, greek yogurt, hummus, sugar, gravy, soy sauce, cream, raisins",
        "teaspoon" to "sugar, butter, honey, jam, olive oil, peanut butter, mustard, marmite",
        "dessertspoon" to "peanut butter, honey, jam, sugar, greek yogurt",
        "spoon" to "sugar, rice, mashed potato, peanut butter, honey, greek yogurt, jam, gravy",
        "scoop" to "ice cream, protein powder, mashed potato",
        "splash" to "milk, oat milk, cream, soy sauce, almond milk",
        "knob" to "butter",
        "drizzle" to "olive oil, honey",
        "pinch" to "sugar",
        "tin" to "tuna, baked beans, coke, tomato soup, lager, chickpeas, diet coke, sweetcorn, kidney beans, energy drink",
        "pack" to "crisps, instant noodles, popcorn, sweets, maltesers, prawns, biscuit",
        "pot" to "yogurt, greek yogurt, hummus, protein yogurt, pot noodle, custard, coleslaw, jelly, rice pudding",
        "portion" to "chips, lasagne, rice, cottage pie, chicken curry, vegetables, pasta, broccoli, macaroni cheese",
        "piece" to "toast, cake, cheese, chocolate, fried chicken, garlic bread, fruit, chicken breast",
        "bar" to "chocolate, protein bar, kit kat, snickers, twix, dark chocolate",
        "bottle" to "beer, coke, water, cider, lager, diet coke, protein shake, smoothie, red wine",
        "carton" to "orange juice, milk, apple juice, custard",
        "square" to "chocolate, dark chocolate, white chocolate",
        "shot" to "espresso, vodka, whisky",
        "measure" to "vodka, whisky",
        "fillet" to "salmon, cod, chicken breast, haddock, sea bass, trout, mackerel",
        "floret" to "broccoli, cauliflower",
        "clove" to "garlic",
        "ladle" to "soup, gravy, stew, custard",
        "wedge" to "lemon, melon, brie, watermelon, lime",
        "stick" to "celery, carrots",
    ).mapValues { (_, text) -> names(text).map { name -> names.firstOrNull { it.words == name.words } ?: name } }

    /** What is mostly counted, weighed or served like that, the likeliest first. */
    fun saidWith(amount: SaidAmount): List<Name> {
        val measure = when {
            amount.unit != null -> amount.unit
            amount.isPoured -> POURED
            amount.grams != null -> WEIGHED
            amount.number != null && amount.number < 1 -> IN_PART
            else -> COUNTED
        }
        return byMeasure[measure] ?: byMeasure.getValue(COUNTED)
    }

    private fun names(text: String): List<Name> =
        text.split(',', '\n').filter(String::isNotBlank).map { Name(it.substringBefore('=').trim(), key = it.substringAfter('=', "").trim()) }

    class Name internal constructor(text: String, key: String) {
        val words: List<String> = SearchText.queryWords(text)

        val key: String by lazy {
            when {
                ':' in key -> key
                key.isNotEmpty() -> "cofid:$key"
                else -> CommonNames.likeliestKeys(words).firstOrNull() ?: ("cofid:" + text.replace(' ', '-'))
            }
        }

        internal val canonicalWords = words.map(Synonyms::canonical)

        internal fun beginsWith(typed: List<String>, canonicalTyped: List<String>): Boolean = typed.size <= words.size && typed.indices.all { index ->
            canonicalTyped[index] == canonicalWords[index] || index == typed.lastIndex && words[index].startsWith(typed[index])
        }
    }

    /** The likeliest first. */
    fun beginningWith(typed: List<String>, among: List<Name> = names): List<Name> {
        if (typed.isEmpty()) return emptyList()
        val canonicalTyped = typed.map(Synonyms::canonical)
        return among.filter { it.beginsWith(typed, canonicalTyped) }.sortedByDescending { it.words == typed }.distinctBy { it.key }
    }

    /** Whether [typed] is the whole name of an everyday food, and not only the beginning of one. */
    fun isWholeName(typed: List<String>): Boolean = CommonNames.likeliestKeys(typed).isNotEmpty() || called(typed) != null

    internal fun called(typed: List<String>): Name? {
        val canonicalTyped = typed.map(Synonyms::canonical)
        return names.firstOrNull { it.canonicalWords == canonicalTyped }
    }
}
