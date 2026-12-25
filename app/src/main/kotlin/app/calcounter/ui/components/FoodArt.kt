package app.calcounter.ui.components

import app.calcounter.R
import app.calcounter.domain.DishPicture
import app.calcounter.domain.FoodKind
import app.calcounter.domain.FoodPicture
import app.calcounter.domain.OwnPicture
import app.calcounter.domain.StatePicture

// Written by tools/build_art.py.
val FoodPicture.drawable: Int
    get() = when (this) {
        is FoodKind -> drawingOf(this)
        is OwnPicture -> drawingOf(this)
        is DishPicture -> drawingOf(this)
        is StatePicture -> drawingOf(this)
    }

@Suppress("CyclomaticComplexMethod")
private fun drawingOf(food: FoodKind): Int = when (food) {
    FoodKind.Apple -> R.drawable.food_apple
    FoodKind.Asparagus -> R.drawable.food_asparagus
    FoodKind.Aubergine -> R.drawable.food_aubergine
    FoodKind.Avocado -> R.drawable.food_avocado
    FoodKind.Bacon -> R.drawable.food_bacon
    FoodKind.Bagel -> R.drawable.food_bagel
    FoodKind.Banana -> R.drawable.food_banana
    FoodKind.Bar -> R.drawable.food_bar
    FoodKind.Beans -> R.drawable.food_beans
    FoodKind.Beer -> R.drawable.food_beer
    FoodKind.Biscuit -> R.drawable.food_biscuit
    FoodKind.Blueberry -> R.drawable.food_blueberry
    FoodKind.Bread -> R.drawable.food_bread
    FoodKind.Breaded -> R.drawable.food_breaded
    FoodKind.Broccoli -> R.drawable.food_broccoli
    FoodKind.Burger -> R.drawable.food_burger
    FoodKind.Butter -> R.drawable.food_butter
    FoodKind.Cake -> R.drawable.food_cake
    FoodKind.Carrot -> R.drawable.food_carrot
    FoodKind.Cauliflower -> R.drawable.food_cauliflower
    FoodKind.Cereal -> R.drawable.food_cereal
    FoodKind.Cheese -> R.drawable.food_cheese
    FoodKind.Chicken -> R.drawable.food_chicken
    FoodKind.Chilli -> R.drawable.food_chilli
    FoodKind.Chips -> R.drawable.food_chips
    FoodKind.Chocolate -> R.drawable.food_chocolate
    FoodKind.Coffee -> R.drawable.food_coffee
    FoodKind.Cola -> R.drawable.food_cola
    FoodKind.Crisps -> R.drawable.food_crisps
    FoodKind.Croissant -> R.drawable.food_croissant
    FoodKind.Cucumber -> R.drawable.food_cucumber
    FoodKind.Curry -> R.drawable.food_curry
    FoodKind.Egg -> R.drawable.food_egg
    FoodKind.Fish -> R.drawable.food_fish
    FoodKind.Fruit -> R.drawable.food_fruit
    FoodKind.Garlic -> R.drawable.food_garlic
    FoodKind.Grapes -> R.drawable.food_grapes
    FoodKind.GreenBeans -> R.drawable.food_greenbeans
    FoodKind.Ham -> R.drawable.food_ham
    FoodKind.Honey -> R.drawable.food_honey
    FoodKind.Houmous -> R.drawable.food_houmous
    FoodKind.IceCream -> R.drawable.food_icecream
    FoodKind.Jam -> R.drawable.food_jam
    FoodKind.Juice -> R.drawable.food_juice
    FoodKind.Ketchup -> R.drawable.food_ketchup
    FoodKind.Leaf -> R.drawable.food_leaf
    FoodKind.Lemon -> R.drawable.food_lemon
    FoodKind.Lentils -> R.drawable.food_lentils
    FoodKind.Mango -> R.drawable.food_mango
    FoodKind.Mayo -> R.drawable.food_mayo
    FoodKind.Melon -> R.drawable.food_melon
    FoodKind.Milk -> R.drawable.food_milk
    FoodKind.Mince -> R.drawable.food_mince
    FoodKind.Mushroom -> R.drawable.food_mushroom
    FoodKind.Noodles -> R.drawable.food_noodles
    FoodKind.Nuts -> R.drawable.food_nuts
    FoodKind.Oats -> R.drawable.food_oats
    FoodKind.Oil -> R.drawable.food_oil
    FoodKind.Onion -> R.drawable.food_onion
    FoodKind.Orange -> R.drawable.food_orange
    FoodKind.Pan -> R.drawable.food_pan
    FoodKind.Pasta -> R.drawable.food_pasta
    FoodKind.Peach -> R.drawable.food_peach
    FoodKind.PeanutButter -> R.drawable.food_peanutbutter
    FoodKind.Pear -> R.drawable.food_pear
    FoodKind.Peas -> R.drawable.food_peas
    FoodKind.Pepper -> R.drawable.food_pepper
    FoodKind.Pie -> R.drawable.food_pie
    FoodKind.Pineapple -> R.drawable.food_pineapple
    FoodKind.Pizza -> R.drawable.food_pizza
    FoodKind.Plate -> R.drawable.food_plate
    FoodKind.Potato -> R.drawable.food_potato
    FoodKind.Prawn -> R.drawable.food_prawn
    FoodKind.Pudding -> R.drawable.food_pudding
    FoodKind.Raspberry -> R.drawable.food_raspberry
    FoodKind.Rice -> R.drawable.food_rice
    FoodKind.Roll -> R.drawable.food_roll
    FoodKind.Salad -> R.drawable.food_salad
    FoodKind.Salmon -> R.drawable.food_salmon
    FoodKind.Sandwich -> R.drawable.food_sandwich
    FoodKind.Sauce -> R.drawable.food_sauce
    FoodKind.Sausage -> R.drawable.food_sausage
    FoodKind.Seasoning -> R.drawable.food_seasoning
    FoodKind.Shake -> R.drawable.food_shake
    FoodKind.Soup -> R.drawable.food_soup
    FoodKind.Spirits -> R.drawable.food_spirits
    FoodKind.Steak -> R.drawable.food_steak
    FoodKind.Strawberry -> R.drawable.food_strawberry
    FoodKind.Sugar -> R.drawable.food_sugar
    FoodKind.Supplement -> R.drawable.food_supplement
    FoodKind.Sushi -> R.drawable.food_sushi
    FoodKind.Sweetcorn -> R.drawable.food_sweetcorn
    FoodKind.SweetPotato -> R.drawable.food_sweetpotato
    FoodKind.Sweets -> R.drawable.food_sweets
    FoodKind.Tea -> R.drawable.food_tea
    FoodKind.Tofu -> R.drawable.food_tofu
    FoodKind.Tomato -> R.drawable.food_tomato
    FoodKind.Vegetables -> R.drawable.food_vegetables
    FoodKind.Water -> R.drawable.food_water
    FoodKind.Wine -> R.drawable.food_wine
    FoodKind.Wrap -> R.drawable.food_wrap
    FoodKind.Yogurt -> R.drawable.food_yogurt
}

@Suppress("CyclomaticComplexMethod")
private fun drawingOf(food: OwnPicture): Int = when (food) {
    OwnPicture.AvocadoOnToast -> R.drawable.food_avocadoontoast
    OwnPicture.Baguette -> R.drawable.food_baguette
    OwnPicture.BatteredFish -> R.drawable.food_batteredfish
    OwnPicture.BeansOnToast -> R.drawable.food_beansontoast
    OwnPicture.Beetroot -> R.drawable.food_beetroot
    OwnPicture.BlackPudding -> R.drawable.food_blackpudding
    OwnPicture.BoiledEgg -> R.drawable.food_boiledegg
    OwnPicture.Brie -> R.drawable.food_brie
    OwnPicture.Brownie -> R.drawable.food_brownie
    OwnPicture.BubbleTea -> R.drawable.food_bubbletea
    OwnPicture.Butternut -> R.drawable.food_butternut
    OwnPicture.Caterpillar -> R.drawable.food_caterpillar
    OwnPicture.Celery -> R.drawable.food_celery
    OwnPicture.Cheesecake -> R.drawable.food_cheesecake
    OwnPicture.CheeseOnToast -> R.drawable.food_cheeseontoast
    OwnPicture.Cherry -> R.drawable.food_cherry
    OwnPicture.CherryTomatoes -> R.drawable.food_cherrytomatoes
    OwnPicture.ChickenBreast -> R.drawable.food_chickenbreast
    OwnPicture.ChickenWings -> R.drawable.food_chickenwings
    OwnPicture.ChocIce -> R.drawable.food_chocice
    OwnPicture.Chop -> R.drawable.food_chop
    OwnPicture.ChristmasPudding -> R.drawable.food_christmaspudding
    OwnPicture.CinnamonSwirl -> R.drawable.food_cinnamonswirl
    OwnPicture.Cocktail -> R.drawable.food_cocktail
    OwnPicture.Coconut -> R.drawable.food_coconut
    OwnPicture.CottagePie -> R.drawable.food_cottagepie
    OwnPicture.Courgette -> R.drawable.food_courgette
    OwnPicture.Cracker -> R.drawable.food_cracker
    OwnPicture.Cream -> R.drawable.food_cream
    OwnPicture.Crumble -> R.drawable.food_crumble
    OwnPicture.Crumpet -> R.drawable.food_crumpet
    OwnPicture.Cupcake -> R.drawable.food_cupcake
    OwnPicture.CustardCream -> R.drawable.food_custardcream
    OwnPicture.CustardTart -> R.drawable.food_custardtart
    OwnPicture.Digestive -> R.drawable.food_digestive
    OwnPicture.Doughnut -> R.drawable.food_doughnut
    OwnPicture.DriedFruit -> R.drawable.food_driedfruit
    OwnPicture.Dumpling -> R.drawable.food_dumpling
    OwnPicture.Eclair -> R.drawable.food_eclair
    OwnPicture.EggsOnToast -> R.drawable.food_eggsontoast
    OwnPicture.EnergyDrink -> R.drawable.food_energydrink
    OwnPicture.Feta -> R.drawable.food_feta
    OwnPicture.FishCake -> R.drawable.food_fishcake
    OwnPicture.FishFillet -> R.drawable.food_fishfillet
    OwnPicture.FishFingers -> R.drawable.food_fishfingers
    OwnPicture.Fizz -> R.drawable.food_fizz
    OwnPicture.Flapjack -> R.drawable.food_flapjack
    OwnPicture.Flour -> R.drawable.food_flour
    OwnPicture.Gingerbread -> R.drawable.food_gingerbread
    OwnPicture.Gravy -> R.drawable.food_gravy
    OwnPicture.GreenGrapes -> R.drawable.food_greengrapes
    OwnPicture.GreenPepper -> R.drawable.food_greenpepper
    OwnPicture.GreenTea -> R.drawable.food_greentea
    OwnPicture.GummyBears -> R.drawable.food_gummybears
    OwnPicture.Halloumi -> R.drawable.food_halloumi
    OwnPicture.Hamburger -> R.drawable.food_hamburger
    OwnPicture.HotChocolate -> R.drawable.food_hotchocolate
    OwnPicture.HotCrossBun -> R.drawable.food_hotcrossbun
    OwnPicture.HotDog -> R.drawable.food_hotdog
    OwnPicture.IcedCoffee -> R.drawable.food_icedcoffee
    OwnPicture.JacketPotato -> R.drawable.food_jacketpotato
    OwnPicture.Jelly -> R.drawable.food_jelly
    OwnPicture.Kiwi -> R.drawable.food_kiwi
    OwnPicture.Lasagne -> R.drawable.food_lasagne
    OwnPicture.Latte -> R.drawable.food_latte
    OwnPicture.Leek -> R.drawable.food_leek
    OwnPicture.Lemonade -> R.drawable.food_lemonade
    OwnPicture.Lime -> R.drawable.food_lime
    OwnPicture.Lolly -> R.drawable.food_lolly
    OwnPicture.MacaroniCheese -> R.drawable.food_macaronicheese
    OwnPicture.Maki -> R.drawable.food_maki
    OwnPicture.Mash -> R.drawable.food_mash
    OwnPicture.Meatballs -> R.drawable.food_meatballs
    OwnPicture.Milkshake -> R.drawable.food_milkshake
    OwnPicture.Millionaires -> R.drawable.food_millionaires
    OwnPicture.MincePie -> R.drawable.food_mincepie
    OwnPicture.Mozzarella -> R.drawable.food_mozzarella
    OwnPicture.Muffin -> R.drawable.food_muffin
    OwnPicture.Naan -> R.drawable.food_naan
    OwnPicture.Nachos -> R.drawable.food_nachos
    OwnPicture.NutRoast -> R.drawable.food_nutroast
    OwnPicture.Olive -> R.drawable.food_olive
    OwnPicture.Omelette -> R.drawable.food_omelette
    OwnPicture.OnionRings -> R.drawable.food_onionrings
    OwnPicture.Orangeade -> R.drawable.food_orangeade
    OwnPicture.Pancakes -> R.drawable.food_pancakes
    OwnPicture.Parsnip -> R.drawable.food_parsnip
    OwnPicture.Pasty -> R.drawable.food_pasty
    OwnPicture.Peanut -> R.drawable.food_peanut
    OwnPicture.Pesto -> R.drawable.food_pesto
    OwnPicture.Plum -> R.drawable.food_plum
    OwnPicture.Popcorn -> R.drawable.food_popcorn
    OwnPicture.Profiteroles -> R.drawable.food_profiteroles
    OwnPicture.ProteinPowder -> R.drawable.food_proteinpowder
    OwnPicture.Quiche -> R.drawable.food_quiche
    OwnPicture.Ribs -> R.drawable.food_ribs
    OwnPicture.RiceCake -> R.drawable.food_ricecake
    OwnPicture.RicePudding -> R.drawable.food_ricepudding
    OwnPicture.Roast -> R.drawable.food_roast
    OwnPicture.RoastChicken -> R.drawable.food_roastchicken
    OwnPicture.RoastPotatoes -> R.drawable.food_roastpotatoes
    OwnPicture.Salami -> R.drawable.food_salami
    OwnPicture.Samosa -> R.drawable.food_samosa
    OwnPicture.SausageRoll -> R.drawable.food_sausageroll
    OwnPicture.Scone -> R.drawable.food_scone
    OwnPicture.ScotchEgg -> R.drawable.food_scotchegg
    OwnPicture.ScrambledEgg -> R.drawable.food_scrambledegg
    OwnPicture.Skewer -> R.drawable.food_skewer
    OwnPicture.Smoothie -> R.drawable.food_smoothie
    OwnPicture.SoftCheese -> R.drawable.food_softcheese
    OwnPicture.SpringRoll -> R.drawable.food_springroll
    OwnPicture.Sprout -> R.drawable.food_sprout
    OwnPicture.Stuffing -> R.drawable.food_stuffing
    OwnPicture.SwissRoll -> R.drawable.food_swissroll
    OwnPicture.Taco -> R.drawable.food_taco
    OwnPicture.Teacake -> R.drawable.food_teacake
    OwnPicture.TinnedFish -> R.drawable.food_tinnedfish
    OwnPicture.Toast -> R.drawable.food_toast
    OwnPicture.Trifle -> R.drawable.food_trifle
    OwnPicture.Waffle -> R.drawable.food_waffle
    OwnPicture.WheatBiscuits -> R.drawable.food_wheatbiscuits
    OwnPicture.WhiteWine -> R.drawable.food_whitewine
    OwnPicture.YellowPepper -> R.drawable.food_yellowpepper
    OwnPicture.Yorkshire -> R.drawable.food_yorkshire
}

@Suppress("CyclomaticComplexMethod")
private fun drawingOf(food: DishPicture): Int = when (food) {
    DishPicture.Bolognese -> R.drawable.food_bolognese
    DishPicture.Breakfast -> R.drawable.food_breakfast
    DishPicture.ChilliConCarne -> R.drawable.food_chilliconcarne
    DishPicture.FishAndChips -> R.drawable.food_fishandchips
    DishPicture.RiceBowl -> R.drawable.food_ricebowl
    DishPicture.RoastDinner -> R.drawable.food_roastdinner
    DishPicture.SausageAndMash -> R.drawable.food_sausageandmash
    DishPicture.SteakAndChips -> R.drawable.food_steakandchips
    DishPicture.Stew -> R.drawable.food_stew
}

@Suppress("CyclomaticComplexMethod")
private fun drawingOf(food: StatePicture): Int = when (food) {
    StatePicture.BoiledPotatoes -> R.drawable.food_boiledpotatoes
    StatePicture.DryNoodles -> R.drawable.food_drynoodles
    StatePicture.DryOats -> R.drawable.food_dryoats
    StatePicture.DryPasta -> R.drawable.food_drypasta
    StatePicture.DryPulses -> R.drawable.food_drypulses
    StatePicture.DryRice -> R.drawable.food_dryrice
    StatePicture.Patty -> R.drawable.food_patty
    StatePicture.RawBacon -> R.drawable.food_rawbacon
    StatePicture.RawChicken -> R.drawable.food_rawchicken
    StatePicture.RawChickenBreast -> R.drawable.food_rawchickenbreast
    StatePicture.RawChop -> R.drawable.food_rawchop
    StatePicture.RawMince -> R.drawable.food_rawmince
    StatePicture.RawPatty -> R.drawable.food_rawpatty
    StatePicture.RawPrawn -> R.drawable.food_rawprawn
    StatePicture.RawSalmon -> R.drawable.food_rawsalmon
    StatePicture.RawSausage -> R.drawable.food_rawsausage
    StatePicture.RawSteak -> R.drawable.food_rawsteak
    StatePicture.WholeEgg -> R.drawable.food_wholeegg
}
