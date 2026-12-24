package app.calcounter.domain

enum class FoodPicture(private val names: String, private val categories: String = "") {
    Chicken("chicken|turkey|poultry|drumstick|thigh|wing|poussin|duck|goose|kfc", "MC"),
    Breaded("nugget|mcnugget|goujon|kiev|breaded chicken|chicken dipper|popcorn chicken|chicken strip|chicken tender|schnitzel|scampi|croquette|falafel|hash brown|bhaji|pakora|onion ring|chicken ball"),
    Steak("steak|beef|lamb|pork|gammon|chop|brisket|veal|venison|joint|rib|liver|kidney|roast|doner meat|jerky|biltong", "MA"),
    Mince("mince|minced beef|quorn piece|bolognese sauce|chilli con carne|beef chilli|meatball|haggis|faggot"),
    Burger("burger|big mac|whopper|cheeseburger|hamburger|quarter pounder|royale|mccrispy|mcspicy|mcplant|big tasty|mayo chicken|bacon king|stacker|zinger"),
    Sausage("sausage|chorizo|salami|pepperoni|hot dog|hotdog|frankfurter|saveloy|black pudding|chipolata|pepperami|toad|pig in blanket", "MI"),
    Bacon("devils on horseback|bacon|pancetta|rasher|lardon"),
    Salmon("salmon|trout"),
    Fish("fish|cod|haddock|sea bass|mackerel|tuna|sardine|plaice|pollock|halibut|tuna steak|fish finger|fish cake|anchovy|kipper|basa|tilapia|hake|herring", "J"),
    Prawn("prawn|shrimp|crab|lobster|squid|calamari|mussel|langoustine|crayfish|prawn cocktail|seafood cocktail", "JK"),
    Egg("egg|egg white|egg yolk|omelette|frittata|shakshuka", "C"),
    Milk("milk|oat drink|almond drink|soya drink|kefir", "BA BC"),
    Yogurt("yogurt|fromage frais|skyr|quark|custard|creme fraiche|tzatziki|raita|rice pudding|protein pudding|mousse|angel delight", "BN BR"),
    Cheese("cheese|cheddar|mozzarella|feta|halloumi|brie|camembert|edam|gouda|parmesan|stilton|gruyere|paneer|ricotta|mascarpone|babybel|red leicester", "BL"),
    Butter("butter|spread|margarine|lard|ghee|suet", "OA"),
    Bread("bread|toast|loaf|ciabatta|focaccia|sourdough|yorkshire pudding|crumpet|teacake|breadcrumb|stuffing|crispbread|melba toast|prawn toast", "AF"),
    Ham("ham|prosciutto|pastrami|corned beef|turkey slice|chicken slice|luncheon meat|spam|parma ham"),
    Wrap("wrap|tortilla|pitta|burrito|fajita|enchilada|taco|kebab|naan|chapati|roti|paratha|dosa|flatbread|poppadom|spring roll|duck pancake|gyros|quesadilla|samosa|twister|papadias|chimichanga"),
    Roll("roll|bap|bun|baguette|panini|brioche|cob|scone|english muffin|hot cross bun|petit pain|sub|stottie|oval bite|banh mi"),
    Bagel("bagel|doughnut|pretzel"),
    Croissant("croissant|pain au chocolat|pain au chocolate|danish pastry|danish|pastry|brioche swirl|cinnamon swirl"),
    Rice("rice|risotto|biryani|couscous|quinoa|bulgur|paella|pilau|grain|kedgeree|wheat|bibimbap|idli", "AC"),
    Pasta("pasta|spaghetti|penne|fusilli|macaroni|macaroni cheese|lasagne|mac and cheese|mac n cheese|mac cheese|pasta bake|orzo|rigatoni|fettuccine|pappardelle|farfalle|conchiglie|ravioli|tortellini|tagliatelle|carbonara|cannelloni|gnocchi|spaghetti bolognese|linguine|moussaka", "AD"),
    Noodles("noodle|chow mein|ramen|pad thai|pot noodle|udon|vermicelli|singapore noodle|instant noodle"),
    Oats("oat|porridge|porridge oat|overnight oat|flour|bran", "AA"),
    Cereal("cereal|cornflake|flake|granola|muesli|weetabix|biscuit weetabix|wheat biscuit|shreddie|hoop|crisped rice|shredded wheat|cheerio|krispie|coco pop|malted wheat|frostie|special k|crunchy nut", "AI"),
    Potato("potato|mash|jacket potato|mashed potato|gratin|dauphinoise|rosti|parsnip|swede|turnip|yam|cassava|plantain", "DA"),
    SweetPotato("sweet potato|butternut squash|pumpkin"),
    Chips("chip|fry|fries|wedge|waffle fry|potato waffle|curly fry", "DAP"),
    Crisps("crisp|tortilla chip|dorito|pringle|popcorn|prawn cracker|quaver|wotsit|nacho|mini cheddar|poppadom crisp|corn snack|hula hoop", "SN"),
    Broccoli("broccoli|tenderstem|kale|pak choi|spring green"),
    Cauliflower("cauliflower"),
    Carrot("carrot|baby carrot"),
    Salad("salad|coleslaw|side salad|slaw", "DR"),
    Leaf("lettuce|spinach|rocket|cabbage|watercress|leek|sprout|brussels sprout|celery|salad leaf|leaf|herb|basil|parsley|coriander|mint|chard", "DG"),
    Tomato("tomato|tomatoes|passata|tomato puree|salsa"),
    Pepper("red pepper|green pepper|yellow pepper|sweet pepper|bell pepper|romano pepper|stuffed pepper|pepper"),
    Chilli("chilli|jalapeno"),
    Onion("onion|shallot|spring onion"),
    Garlic("garlic|ginger"),
    Mushroom("mushroom"),
    Peas("pea|mushy pea|petit pois|edamame|broad bean", "DF"),
    GreenBeans("green bean|mangetout|sugar snap pea|sugar snap|runner bean|fine bean"),
    Asparagus("asparagus"),
    Sweetcorn("sweetcorn|corn|corn on the cob|baby corn"),
    Cucumber("cucumber|gherkin|courgette|pickle|cornichon"),
    Aubergine("aubergine|beetroot|fig|plum|date|prune"),
    Avocado("avocado|guacamole"),
    Apple("apple"),
    Pear("pear"),
    Banana("banana"),
    Orange("orange|satsuma|clementine|tangerine|mandarin|grapefruit|easy peeler", "F"),
    Lemon("lemon|lime"),
    Strawberry("strawberry"),
    Blueberry("blueberry|blackberry|blackcurrant|berry"),
    Raspberry("raspberry"),
    Grapes("grape|raisin|sultana|olive|currant|cherry"),
    Melon("melon|watermelon|fruit cocktail|papaya|kiwi|guava"),
    Pineapple("pineapple"),
    Mango("mango"),
    Peach("peach|nectarine|apricot"),
    Nuts("nut|almond|cashew|walnut|pistachio|pecan|hazelnut|peanut|seed|trail mix|chestnut|mixed nut|brazil nut", "G"),
    PeanutButter("peanut butter|almond butter|nut butter|nutella|chocolate spread|hazelnut spread|biscoff spread|tahini"),
    Jam("jam|marmalade|jelly|lemon curd|conserve|chutney|cranberry sauce"),
    Honey("honey|syrup|treacle|agave", "S"),
    Sugar("sugar|sweetener|stevia"),
    Oil("oil|vinegar", "OC"),
    Ketchup("ketchup|chilli sauce|sriracha|hot sauce|barbecue sauce|brown sauce|sweet chilli sauce"),
    Sauce("sauce|gravy|dressing|pesto|soy sauce|marinade|curry sauce|pasta sauce|paste|stock|marmite|dip|cream|single cream|double cream|whipping cream", "W"),
    Mayo("mayonnaise|salad cream|tartare sauce|aioli|ranch|mustard|horseradish"),
    Seasoning("salt|black pepper|white pepper|spice|seasoning|paprika|cumin|cinnamon|herb mix|curry powder|stock cube|onion salt|celery salt|garlic salt|garam masala|chilli flake"),
    Soup("soup|broth|chowder|miso|pho", "WA"),
    Curry("curry|korma|masala|tikka masala|jalfrezi|madras|balti|rogan josh|bhuna|dal|dhansak|vindaloo|dopiaza|pasanda|butter chicken|saag aloo|saag paneer|aloo gobi|mushroom bhaji|stew|casserole|tagine|goulash|hotpot|sweet and sour chicken|black bean sauce|stroganoff|chilli con carne with rice", "MR"),
    Pizza("pizza|calzone|garlic bread pizza", "AE"),
    Pie("pie|pasty|quiche|tart|sausage roll|apple crumble|crumble|vol au vent|wellington|strudel|steak bake|chicken bake|onion bake|beef bake"),
    Sandwich("sandwich|toastie|butty|sarnie|panini toastie|club sandwich|cheesesteak|tuna melt", "AB"),
    Coffee("coffee|latte|cappuccino|americano|espresso|flat white|mocha|macchiato|frappe|hot chocolate|cocoa|cortado|ovaltine|horlicks", "PA"),
    Tea("tea|green tea|chai|hot toddy|kombucha|matcha"),
    Water("water|sparkling water|soda water|tonic water|lucozade sport|electrolyte"),
    Cola("cola|coke|pepsi|lemonade|fanta|sprite|dr pepper|irn bru|energy drink|red bull|monster|lucozade|tango|ginger beer|vimto|7up", "P"),
    Juice("juice|squash|smoothie|cordial|fruit drink|ribena|apple juice|orange juice|innocent", "PE PCC FC"),
    Beer("beer|lager|ale|stout|bitter|cider|guinness|ipa|pilsner|shandy", "QA QC"),
    Wine("wine|prosecco|champagne|cava|port|sherry|vermouth|sangria|bellini|bucks fizz", "QE"),
    Shake("shake|milkshake|eggnog|protein shake|huel|slimfast|whey drink"),
    Chocolate("chocolate|chocolate bar|chocolate caramel bar|kit kat|mars|twix|snickers|dairy milk|galaxy|maltesers|kinder|bounty|truffle|chocolate egg|creme egg|advent|quality street|celebration|cadbury hero|cadbury rose|after eight|ferrero rocher|lindor|rolo|smartie", "SEA"),
    Biscuit("biscuit|cookie|digestive|shortbread|oatcake|rice cake|corn cake|cracker|flapjack|hobnob|custard cream|ginger nut|jaffa cake|rich tea|breadstick|wafer|bourbon|biscotti|rusk|viennese whirl", "AM"),
    Cake("cake|muffin|brownie|cheesecake|sponge|gateau|cupcake|swiss roll|panettone|stollen|blueberry muffin|chocolate muffin|trifle|tiramisu|profiterole|eclair|meringue|banana bread|yule log|chocolate log|battenberg|cruffin|chouxnut|churro|eton mess|almond slice|angel slice|lemon slice|country slice|bakewell slice|caramel slice|custard slice|cherry slice|chocolate slice|french fancy|fondant fancy|cherry bakewell|chocolate mini roll|rocky road", "AN AS"),
    IceCream("ice cream|ice cream sandwich|sorbet|gelato|ice lolly|magnum|cornetto|frozen yogurt|ice cream bar|sundae|mcflurry|gelado|sorbetto|krushems", "BP"),
    Sweets("sweet|gum|gum jelly|haribo|marshmallow|toffee|fudge|mint sweet|jelly baby|wine gum|liquorice|candy|lollipop|skittles|percy pig", "SEC"),
    Bar("bar|protein bar|cereal bar|granola bar|nakd|graze|energy bar|fruit bar|protein ball|energy ball"),
    Tofu("tofu|tempeh|seitan|quorn"),
    Beans("bean|beanz|baked bean|kidney bean|butter bean|black bean", "DB"),
    Lentils("lentil|chickpea|pulse|split pea"),
    Houmous("houmous|pate|baba ganoush|taramasalata"),
    Sushi("sushi|maki|nigiri|sashimi|poke bowl|onigiri"),
    Pan("stir fry|roasted vegetable|cottage pie|shepherds pie|fried breakfast|full english|paella pan"),
    Pudding("pudding|christmas pudding|pancake|waffle|sticky toffee pudding|bread and butter pudding|sponge pudding|mince pie"),
    Spirits("spirit|vodka|gin|rum|whisky|tequila|brandy|liqueur|baileys|cocktail|bourbon whiskey|spirits|martini|daiquiri|mojito|margarita|cosmopolitan|negroni|spritz|aperol spritz|pina colada|long island iced tea|bloody mary|tequila sunrise|mai tai|white russian|old fashioned|whisky sour|dark and stormy|pimm and lemonade|amaretto sour|caipirinha|sex on the beach|woo woo|moscow mule|black russian|jagerbomb", "QF QI QK Q"),
    Supplement("protein powder|whey|creatine|vitamin|supplement|collagen|pre workout"),
    Plate("gyoza|dumpling|dough ball|bao|bao bun|wonton|dim sum|pierogi"),
    ;

    companion object {
        private val joiners = Regex(",| with | in |\\(| on | - ")
        private val list = Regex(",.*( and |&)")
        private val dishesNamedAfterAList = setOf(Salad, Soup, Pie, Pasta, Curry, Noodles, Juice, Shake, Yogurt, Pudding, Cake)
        private val withoutSugar = Regex("\\b(zero|no added|no|low|reduced|less|without|free from) (added )?sugars?\\b( added)?|\\bsugar[- ]free\\b")
        private val flavouredWith = Regex("[\\w-]+( (and|&) [\\w-]+)? flavou?r(ed)?\\b")
        private val sandwich = Regex("(?<!\\bice cream )\\bsandwich\\b(?! (biscuit|cookie|thin|filler|spread|pickle))|\\bon ([\\w-]+ ){0,3}(bread|baguette|ciabatta|roll|bloomer|bagel)\\b")
        private val breadForToasties = Regex("^ toasties? $|\\btoasties?\\b.*\\b(white|wholemeal|thick|sliced|bread)\\b|\\b(white|wholemeal|thick|super)\\b.*\\btoasties?\\b")
        private val saltAndVinegar = Regex("\\b(sea )?salt (and|&) (\\w+ )?vinegar\\b")
        private val sub = Regex("\\bsub\\s*$")
        private val pizza = Regex("\\bpizza\\b(?! (sauce|topping|seasoning|cheese|mozzarella|flavour))")

        /** "Olive oil & garlic" is an oil, and "Penguin mint" isn't a herb. */
        private val flavours = setOf("salt", "sweet", "black pepper", "cinnamon", "paprika", "cumin", "chilli", "jalapeno", "garlic", "ginger", "mint", "basil", "parsley", "coriander", "herb")

        private val byMostSpecificCategory: List<Pair<String, FoodPicture>> =
            entries.flatMap { picture -> picture.categories.split(' ').filter { it.isNotEmpty() }.map { it to picture } }.sortedByDescending { it.first.length }

        private val byName: Map<String, FoodPicture> by lazy {
            val claims = entries.flatMap { picture -> picture.names.split('|').filter { it.isNotEmpty() }.map { plain(it).joinToString(" ") to picture } }
            claims.groupBy({ it.first }, { it.second }).mapValues { (_, pictures) -> pictures.first() }
        }
        private val longestName: Int by lazy { byName.keys.maxOf { name -> name.count { it == ' ' } + 1 } }

        private fun plain(text: String): List<String> = SearchText.words(text).map(Synonyms::canonical)

        /** English says last what a thing is: a chicken pie is a pie. So the match nearest the end wins, and the longer of two there. */
        fun of(name: String, category: String = "X"): FoodPicture {
            val text = " ${name.lowercase().replace(withoutSugar, " ")} "
            if (saltAndVinegar.containsMatchIn(text)) return ofCategory(category) ?: lastMatch(text.replace(saltAndVinegar, " ")) ?: Crisps
            if (breadForToasties.containsMatchIn(text)) return Bread
            if (sandwich.containsMatchIn(text)) return Sandwich
            if (pizza.containsMatchIn(text)) return Pizza
            if (sub.containsMatchIn(text)) return Roll
            val dish = if (list.containsMatchIn(text)) lastMatch(text)?.takeIf { it in dishesNamedAfterAList } else null
            val mainPart = text.split(joiners).first()
            return dish ?: lastMatch(mainPart.replace(flavouredWith, " ")) ?: lastMatch(mainPart) ?: lastMatch(text) ?: ofCategory(category) ?: Plate
        }

        private fun lastMatch(part: String): FoodPicture? {
            val words = plain(part)
            var flavour: FoodPicture? = null
            for (end in words.size downTo 1) {
                val name = (end - longestName).coerceAtLeast(0).until(end).asSequence().map { start -> words.subList(start, end).joinToString(" ") }.firstOrNull { it in byName } ?: continue
                if (name !in flavours) return byName[name]
                flavour = flavour ?: byName[name]
            }
            return flavour
        }

        private fun ofCategory(category: String): FoodPicture? = byMostSpecificCategory.firstOrNull { (prefix, _) -> category.startsWith(prefix) }?.second
    }
}
