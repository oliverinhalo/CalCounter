package app.calcounter.domain

/** @property hints words that only count when nothing else in the name says what it is, and nor does its shelf in the shop */
enum class FoodKind(private val names: String, private val categories: String = "", private val hints: String = "") : FoodPicture {
    Chicken("chicken|turkey|poultry|drumstick|thigh|wing|poussin|duck|goose|kfc", "MC"),
    Breaded("nugget|mcnugget|goujon|kiev|breaded chicken|chicken dipper|popcorn chicken|chicken strip|chicken tender|schnitzel|scampi|croquette|croqueta|falafel|hash brown|bhaji|pakora|onion ring|chicken ball|arancini|mozzarella stick|mozzarella dipper|potato smile", hints = "tender|southern fried|crispy strip"),
    Steak("steak|beef|lamb|pork|gammon|chop|brisket|veal|venison|joint|rib|liver|kidney|roast|doner meat|jerky|biltong", "MA"),
    Mince("mince|minced beef|beef ragu|quorn piece|bolognese sauce|chilli con carne|beef chilli|meatball|haggis|faggot|kofta"),
    Burger("burger|big mac|whopper|cheeseburger|hamburger|patty|quarter pounder|royale|mccrispy|mcspicy|mcplant|big tasty|mayo chicken|bacon king|stacker|zinger"),
    Sausage("sausage|chorizo|salami|nduja|pepperoni|hot dog|hotdog|frankfurter|saveloy|black pudding|chipolata|pepperami|toad|pig in blanket|salchichon", "MI"),
    Bacon("devils on horseback|bacon|pancetta|guanciale|rasher|lardon"),
    Salmon("salmon|trout"),
    Fish("fish|cod|haddock|sea bass|mackerel|tuna|sardine|plaice|pollock|halibut|tuna steak|fish finger|fish cake|anchovy|kipper|basa|tilapia|hake|herring|fishcake|sea bream|seabass|monkfish|swordfish|whitebait|sprat|pilchard|coley", "J", hints = "fishless"),
    Prawn("prawn|shrimp|crab|lobster|squid|calamari|mussel|langoustine|crayfish|prawn cocktail|seafood cocktail|octopus|cockle|scallop|clam|oyster|surimi", "JK", hints = "seafood"),
    Egg("egg|egg white|egg yolk|omelette|frittata|shakshuka|huevos ranchero", "C"),
    Milk("milk|oat drink|almond drink|soya drink|kefir", "BA BC"),
    Yogurt("yogurt|fromage frais|skyr|quark|custard|creme fraiche|tzatziki|raita|rice pudding|protein pudding|mousse|angel delight|panna cotta|creme brulee|creme dessert|blancmange|kvarg|labneh", "BN BR", hints = "dessert|greek style"),
    Cheese("cheese|cheddar|mozzarella|feta|halloumi|brie|camembert|edam|gouda|parmesan|stilton|gruyere|paneer|ricotta|mascarpone|babybel|red leicester|reggiano|manchego|gorgonzola|emmental|roquefort|burrata|pecorino|welsh rarebit", "BL", hints = "mature|extra mature|melt"),
    Butter("butter|spread|margarine|lard|ghee|suet", "OA"),
    Bread("bread|toast|crouton|loaf|ciabatta|focaccia|sourdough|yorkshire pudding|crumpet|teacake|breadcrumb|stuffing|crispbread|melba toast|prawn toast|bloomer|ryvita", "AF", hints = "farmhouse|wholemeal|multigrain|seeded"),
    Ham("ham|prosciutto|pastrami|corned beef|turkey slice|chicken slice|luncheon meat|spam|parma ham|jamon|bresaola|mortadella", hints = "serrano|iberico|antipasto|antipasti"),
    Wrap("wrap|tortilla|pitta|burrito|fajita|enchilada|taco|kebab|naan|chapati|roti|paratha|dosa|flatbread|poppadom|spring roll|duck pancake|gyros|quesadilla|samosa|twister|papadias|chimichanga"),
    Roll("roll|bap|bun|baguette|panini|brioche|cob|scone|english muffin|hot cross bun|petit pain|sub|stottie|oval bite|banh mi"),
    Bagel("bagel|doughnut|pretzel"),
    Croissant("croissant|pain au chocolat|pain aux raisins|pain au chocolate|danish pastry|danish|pastry|brioche swirl|cinnamon swirl"),
    Rice("rice|risotto|biryani|couscous|quinoa|bulgur|paella|pilau|grain|kedgeree|wheat|bibimbap|idli|cous cous|polenta|pearl barley|pot barley|freekeh|buckwheat|semolina|millet", "AC"),
    Pasta("pasta|spaghetti|penne|fusilli|macaroni|macaroni cheese|lasagne|mac and cheese|mac n cheese|mac cheese|pasta bake|orzo|rigatoni|fettuccine|pappardelle|farfalle|conchiglie|ravioli|tortellini|tortelloni|spaghetti hoop|tagliatelle|carbonara|cannelloni|gnocchi|mezzelune|girasoli|spaghetti bolognese|linguine|moussaka", "AD"),
    Noodles("noodle|laksa|chow mein|ramen|pad thai|pot noodle|udon|vermicelli|singapore noodle|instant noodle"),
    Oats("oat|porridge|porridge oat|overnight oat|flour|cornflour|cornstarch|bran", "AA"),
    Cereal("cereal|cornflake|flake|granola|muesli|weetabix|oatibix|biscuit weetabix|wheat biscuit|shreddie|hoop|crisped rice|shredded wheat|cheerio|krispie|coco pop|malted wheat|frostie|special k|crunchy nut|honey monster|honey monster puff", "AI"),
    Potato("potato|mash|jacket potato|mashed potato|gratin|dauphinoise|rosti|parsnip|swede|turnip|yam|cassava|plantain|roastie", "DA"),
    SweetPotato("sweet potato|butternut squash|pumpkin"),
    Chips("chip|poutine|fry|fries|wedge|waffle fry|potato waffle|curly fry", "DAP"),
    Crisps("crisp|tortilla chip|dorito|pringle|popcorn|prawn cracker|quaver|wotsit|nacho|mini cheddar|poppadom crisp|corn snack|hula hoop|monster munch|pom bear|cheeto|snack a jack|veggie straw|cheese puff|bombay mix|potato snack", "SN", hints = "puff|popped|party mix|seaweed"),
    Broccoli("broccoli|tenderstem|kale|pak choi|spring green|bok choy"),
    Cauliflower("cauliflower"),
    Vegetables("mixed vegetable|vegetable medley", hints = "vegetable|veg"),
    Carrot("carrot|baby carrot"),
    Salad("salad|tabbouleh|coleslaw|side salad|slaw", "DR"),
    Leaf("lettuce|spinach|rocket|cabbage|watercress|leek|sprout|brussels sprout|celery|salad leaf|leaf|herb|basil|parsley|coriander|mint|chard|kimchi|sauerkraut", "DG"),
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
    Cucumber("cucumber|gherkin|courgette|pickle|cornichon|artichoke|radish|daikon|caper"),
    Aubergine("aubergine|beetroot|fig|plum|date|prune"),
    Avocado("avocado|guacamole"),
    Apple("apple"),
    Pear("pear"),
    Banana("banana"),
    Orange("orange|satsuma|clementine|tangerine|mandarin|grapefruit|easy peeler"),
    Lemon("lemon|lime"),
    Strawberry("strawberry"),
    Blueberry("blueberry|blackberry|blackcurrant|berry", hints = "goji berry|cranberry|pomegranate"),
    Raspberry("raspberry"),
    Grapes("grape|raisin|sultana|olive|currant|cherry"),
    Melon("melon|watermelon|papaya|kiwi|guava"),
    Fruit("fruit salad|fruit cocktail|fruit medley|fruit platter|jackfruit|gooseberry|damson|greengage|kumquat|persimmon|sharon fruit|star fruit", "F", hints = "fruit|mixed fruit|tropical fruit|summer fruit|exotic fruit|passion fruit|compote|dragon fruit|lychee|rhubarb"),
    Pineapple("pineapple"),
    Mango("mango"),
    Peach("peach|nectarine|apricot"),
    Nuts("nut|almond|cashew|walnut|pistachio|pecan|hazelnut|peanut|seed|trail mix|desiccated coconut|chestnut|mixed nut|brazil nut|flaxseed|linseed|chia", "G", hints = "coconut"),
    PeanutButter("peanut butter|almond butter|cashew butter|pistachio spread|pistachio cream|nut butter|nutella|chocolate spread|hazelnut spread|biscoff spread|tahini"),
    Jam("jam|marmalade|jelly|lemon curd|conserve|chutney|cranberry sauce|passion fruit curd|relish", hints = "curd"),
    Honey("honey|syrup|treacle|agave|molasses", "S"),
    Sugar("sugar|sweetener|stevia|icing|sprinkle"),
    Oil("oil|vinegar|cooking spray", "OC", hints = "balsamic"),
    Ketchup("ketchup|chilli sauce|sriracha|hot sauce|barbecue sauce|brown sauce|sweet chilli sauce"),
    Sauce("sauce|gravy|dressing|pesto|soy sauce|marinade|curry sauce|pasta sauce|paste|stock|marmite|dip|cream|single cream|double cream|whipping cream|yeast extract|vegemite|glaze|harissa|gochujang", "W"),
    Mayo("mayonnaise|salad cream|tartare sauce|aioli|ranch|mustard|horseradish|horse radish"),
    Seasoning("salt|black pepper|white pepper|spice|seasoning|paprika|cumin|cinnamon|herb mix|curry powder|stock cube|onion salt|celery salt|garlic salt|garam masala|chilli flake|bicarbonate of soda|baking soda|baking powder|yeast|turmeric|rosemary|thyme|oregano|wasabi|nutmeg|bouillon"),
    Soup("soup|broth|chowder|miso|pho", "WA"),
    Curry("curry|korma|masala|tikka masala|jalfrezi|madras|balti|rogan josh|bhuna|dal|dhansak|vindaloo|dopiaza|pasanda|butter chicken|saag aloo|saag paneer|aloo gobi|mushroom bhaji|stew|casserole|tagine|goulash|hotpot|sweet and sour chicken|black bean sauce|stroganoff|chilli con carne with rice|coq au vin|jambalaya", "MR"),
    Pizza("pizza|calzone|garlic bread pizza", "AE"),
    Pie("pie|pasty|quiche|tart|sausage roll|apple crumble|crumble|vol au vent|wellington|strudel|steak bake|steak slice|chicken bake|onion bake|beef bake|jamaican patty"),
    Sandwich("sandwich|toastie|butty|sarnie|panini toastie|club sandwich|cheesesteak|tuna melt", "AB"),
    Coffee("coffee|latte|cappuccino|americano|espresso|flat white|mocha|macchiato|frappe|hot chocolate|cocoa|cortado|babyccino|ovaltine|horlicks|cacao powder", "PA"),
    Tea("tea|green tea|chai|hot toddy|kombucha|matcha"),
    Water("water|sparkling water|soda water|tonic water|lucozade sport|electrolyte"),
    Cola("cola|coke|pepsi|lemonade|fanta|sprite|dr pepper|irn bru|energy drink|red bull|monster|lucozade|tango|ginger beer|root beer|vimto|7up|cream soda|fizzy drink|soft drink|cherryade|limeade", "P", hints = "soda|energy|fizz|drink"),
    Juice("juice|squash|smoothie|cordial|fruit drink|ribena|apple juice|orange juice|innocent|fruit and barley|barley water|fruit shot|aloe vera drink|turmeric shot|ginger shot", "PE PCC FC", hints = "punch|aloe vera|elderflower"),
    Beer("beer|lager|ale|stout|bitter|cider|guinness|ipa|pilsner|shandy", "QA QC"),
    Wine("wine|prosecco|champagne|cava|port|sherry|vermouth|sangria|bellini|bucks fizz", "QE"),
    Shake("shake|milkshake|eggnog|protein shake|huel|slimfast|whey drink|protein drink|meal replacement"),
    Chocolate("chocolate|chocolate bar|chocolate caramel bar|kit kat|mars|twix|snickers|dairy milk|galaxy|maltesers|kinder|bounty|truffle|chocolate egg|easter egg|mini egg|creme egg|advent|quality street|celebration|cadbury hero|cadbury rose|after eight|ferrero rocher|lindor|rolo|smartie|kitkat|kitkat chunky|wispa|aero|milkybar|crunchie|freddo", "SEA", hints = "choc|choco|chocolat|cacao|twirl"),
    Biscuit("biscuit|cookie|digestive|shortbread|oatcake|rice cake|corn cake|cracker|flapjack|hobnob|brandy snap|custard cream|ginger nut|jaffa cake|rich tea|breadstick|wafer|wafer roll|bourbon|biscotti|rusk|viennese whirl|gingerbread|gingerbread man|lebkuchen|shortcake|oreo|macaron|macaroon|madeleine|amaretti|speculoos|party ring", "AM", hints = "millionaire|biscoff"),
    Cake("cake|muffin|brownie|cheesecake|sponge|gateau|cupcake|swiss roll|panettone|stollen|blueberry muffin|chocolate muffin|trifle|tiramisu|profiterole|eclair|meringue|banana bread|yule log|chocolate log|battenberg|cruffin|chouxnut|churro|eton mess|almond slice|angel slice|lemon slice|country slice|bakewell slice|caramel slice|custard slice|cherry slice|chocolate slice|french fancy|fondant fancy|cherry bakewell|chocolate mini roll|rocky road|caterpillar|yum yum|traybake|blondie|lamington|tiffin|pavlova|roulade", "AN AS"),
    IceCream("ice cream|ice cream sandwich|sorbet|gelato|ice lolly|magnum|cornetto|frozen yogurt|ice cream bar|sundae|mcflurry|gelado|sorbetto|krushems|icecream|ice pop|freeze pop", "BP", hints = "lolly"),
    Sweets("sweet|gum|gum jelly|haribo|marshmallow|toffee|fudge|mint sweet|jelly baby|wine gum|liquorice|candy|lollipop|skittles|percy pig|gummy|gummy bear|jelly tot|pastille|fruit pastille|turkish delight|honeycomb|sherbet|sherbet lemon|jelly bean|cola bottle|mint humbug|mint imperial|strawberry lace|flying saucer|bonbon|nougat|mochi|pick and mix", "SEC", hints = "mallow|bubblegum|fizzy|sour|bear|worm|chew"),
    Bar("bar|protein bar|cereal bar|granola bar|nakd|graze|energy bar|fruit bar|protein ball|energy ball", hints = "protein bite"),
    Tofu("tofu|tempeh|seitan|soya mince|soya chunk|quorn|bean curd|soybean curd"),
    Beans("bean|beanz|baked bean|kidney bean|butter bean|black bean", "DB"),
    Lentils("lentil|chickpea|pulse|split pea"),
    Houmous("houmous|pate|baba ganoush|taramasalata"),
    Sushi("sushi|sushi roll|california roll|maki|nigiri|sashimi|poke bowl|onigiri"),
    Pan("stir fry|roasted vegetable|cottage pie|shepherds pie|fried breakfast|full english|paella pan"),
    Pudding("pudding|christmas pudding|pancake|waffle|sticky toffee pudding|bread and butter pudding|sponge pudding|mince pie"),
    Spirits("spirit|vodka|gin|rum|whisky|tequila|brandy|liqueur|baileys|cocktail|bourbon whiskey|spirits|martini|daiquiri|mojito|margarita|cosmopolitan|negroni|spritz|aperol spritz|pina colada|long island iced tea|bloody mary|tequila sunrise|mai tai|white russian|old fashioned|whisky sour|dark and stormy|pimm and lemonade|amaretto sour|caipirinha|sex on the beach|woo woo|moscow mule|black russian|jagerbomb", "QF QI QK Q"),
    Supplement("protein powder|whey|creatine|vitamin|supplement|collagen|pre workout|isolate|mass gainer|casein|bcaa|glutamine|energy gel|spirulina|ashwagandha|moringa|psyllium husk|super green|vitamin gummy|multivitamin gummy|creatine gummy", hints = "protein|gel|hydration|gainer|probiotic|multivitamin"),
    Plate("gyoza|dumpling|dough ball|bao|bao bun|wonton|dim sum|pierogi"),
    ;

    companion object {
        private val joiners = Regex(",| with | in |\\(| on | - ")
        private val list = Regex(",.*( and |&)")
        private val dishesNamedAfterAList = setOf(Salad, Soup, Pie, Pasta, Curry, Noodles, Juice, Shake, Yogurt, Pudding, Cake)
        private val withoutSugar = Regex("\\b(zero|no added|no|low|reduced|less|without|free from) (added )?sugars?\\b( added)?|\\bsugar[- ]free\\b")
        private val shareOfCocoa = Regex("\\b\\d{1,2} ?% (cocoa|cacao)\\b")
        private val flavouredWith = Regex("[\\w-]+( (and|&) [\\w-]+)? flavou?r(ed)?\\b")
        private val sandwich = Regex("(?<!\\bice cream )\\bsandwich\\b(?! (biscuit|cookie|thin|filler|spread|pickle))|\\bon ([\\w-]+ ){0,3}(bread|baguette|ciabatta|roll|bloomer|bagel)\\b")
        private val breadForToasties = Regex("^ toasties? $|\\btoasties?\\b.*\\b(white|wholemeal|thick|sliced|bread)\\b|\\b(white|wholemeal|thick|super)\\b.*\\btoasties?\\b")
        private val saltAndVinegar = Regex("\\b(sea )?salt (and|&) (\\w+ )?vinegar\\b")
        private val sub = Regex("\\bsub\\s*$")
        private val pizza = Regex("\\bpizza\\b(?! (sauce|topping|seasoning|cheese|mozzarella|flavour))")

        /** "Olive oil & garlic" is an oil, and "Penguin mint" isn't a herb. */
        private val flavours = setOf("salt", "sweet", "black pepper", "cinnamon", "paprika", "cumin", "chilli", "jalapeno", "garlic", "ginger", "mint", "basil", "parsley", "coriander", "herb",
            "rosemary", "thyme", "oregano", "turmeric", "wasabi", "honeycomb", "nougat", "oreo", "speculoos", "chia", "flaxseed")

        private val byMostSpecificCategory: List<Pair<String, FoodKind>> =
            entries.flatMap { kind -> kind.categories.split(' ').filter { it.isNotEmpty() }.map { it to kind } }.sortedByDescending { it.first.length }

        private val byName by lazy { kindsBy(FoodKind::names) }
        private val byHint by lazy { kindsBy(FoodKind::hints) }
        private val longestName: Int by lazy { byName.keys.maxOf { it.size } }

        private fun kindsBy(words: (FoodKind) -> String): Map<List<String>, FoodKind> {
            val claims = entries.flatMap { kind -> words(kind).split('|').filter { it.isNotEmpty() }.map { plain(it) to kind } }
            return claims.groupBy({ it.first }, { it.second }).mapValues { (_, kinds) -> kinds.first() }
        }

        internal fun mainPart(name: String): String = " ${name.lowercase()} ".split(joiners).first()

        internal fun plain(text: String): List<String> = SearchText.words(text).map(Synonyms::canonical)

        fun of(name: String, category: String = "X"): FoodKind = recognise(name, category).kind

        /** English says last what a thing is: a chicken pie is a pie. So the match nearest the end wins, and the longer of two there. */
        internal fun recognise(name: String, category: String): Recognised {
            val text = " ${name.lowercase().replace(withoutSugar, " ").replace(shareOfCocoa, " ")} "
            if (saltAndVinegar.containsMatchIn(text)) return ofCategory(category) ?: lastMatch(text.replace(saltAndVinegar, " ")) ?: Recognised(Crisps)
            if (breadForToasties.containsMatchIn(text)) return Recognised(Bread)
            if (sandwich.containsMatchIn(text)) return Recognised(Sandwich)
            if (pizza.containsMatchIn(text)) return Recognised(Pizza)
            if (sub.containsMatchIn(text)) return Recognised(Roll)
            val dish = if (list.containsMatchIn(text)) lastMatch(text)?.takeIf { it.kind in dishesNamedAfterAList } else null
            val mainPart = text.split(joiners).first()
            val main = lastMatch(mainPart.replace(flavouredWith, " ")) ?: lastMatch(mainPart)
            return dish ?: main?.followedBy(text.removePrefix(mainPart)) ?: lastMatch(text) ?: ofCategory(category)
                ?: lastMatch(mainPart, byHint) ?: lastMatch(text, byHint) ?: Recognised(Plate)
        }

        private fun lastMatch(part: String, kinds: Map<List<String>, FoodKind> = byName): Recognised? {
            val words = plain(part)
            var flavour: Recognised? = null
            for (end in words.size downTo 1) {
                val start = ((end - longestName).coerceAtLeast(0) until end).firstOrNull { words.subList(it, end) in kinds } ?: continue
                val name = words.subList(start, end)
                val match = Recognised(kinds.getValue(name), words, start until end)
                if (name.joinToString(" ") !in flavours) return match
                flavour = flavour ?: match
            }
            return flavour
        }

        private fun ofCategory(category: String): Recognised? = byMostSpecificCategory.firstOrNull { (prefix, _) -> category.startsWith(prefix) }?.let { Recognised(it.second) }
    }
}

/**
 * @property namedBy which of the [words] said so; none if it was told another way
 * @property rest what follows after them, such as "in brine"
 */
internal class Recognised(val kind: FoodKind, private val words: List<String> = emptyList(), val namedBy: IntRange = IntRange.EMPTY, private val rest: String = "") {
    val allWords: List<String> by lazy { words + FoodKind.plain(rest) }

    fun followedBy(rest: String) = Recognised(kind, words, namedBy, rest)
}
