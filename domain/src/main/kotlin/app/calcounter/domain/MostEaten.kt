package app.calcounter.domain

/** What someone in the UK is most likely typing after the first letters: "chi" is on its way to chicken, not to chimichanga. */
object MostEaten {
    /**
     * The likeliest first among those that begin alike. The food behind a name is what [CommonNames] makes of it, or else the
     * one that is called exactly that, unless its key follows.
     */
    val names: List<Name> = """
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
        fish fingers, fish, feta, flat white, fried egg = egg, fried rice, full english breakfast = menu:hungry-horse-full-english-breakfast, falafel, flapjack, french fries, fajita,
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
    """.trimIndent().split(',', '\n').filter(String::isNotBlank).map { Name(it.substringBefore('=').trim(), key = it.substringAfter('=', "").trim()) }

    class Name internal constructor(text: String, key: String) {
        val words: List<String> = SearchText.queryWords(text)

        val key: String = when {
            ':' in key -> key
            key.isNotEmpty() -> "cofid:$key"
            else -> CommonNames.likeliestKeys(words).firstOrNull() ?: ("cofid:" + text.replace(' ', '-'))
        }

        private val canonicalWords = words.map(Synonyms::canonical)

        internal fun beginsWith(typed: List<String>, canonicalTyped: List<String>): Boolean = typed.size <= words.size && typed.indices.all { index ->
            canonicalTyped[index] == canonicalWords[index] || index == typed.lastIndex && words[index].startsWith(typed[index])
        }
    }

    /** The likeliest first. */
    fun beginningWith(typed: List<String>): List<Name> {
        if (typed.isEmpty()) return emptyList()
        val canonicalTyped = typed.map(Synonyms::canonical)
        return names.filter { it.beginsWith(typed, canonicalTyped) }.sortedByDescending { it.words == typed }.distinctBy { it.key }
    }
}
