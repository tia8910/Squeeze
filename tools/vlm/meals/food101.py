"""Food-101 classes and the scan's foods that count as right. Food-101 has no licence for reuse: it is only ever a test."""
M=dict(l.split(':') for l in '''apple_pie:Apple pie
baby_back_ribs:Ribs
baklava:Konafa
beef_carpaccio:Beef steak|Sashimi|Beef
beef_tartare:Minced beef|Sashimi
beet_salad:Beetroot|Salad|Greek salad
beignets:Doughnut
bibimbap:Bibimbap
bread_pudding:Pudding|Cake|Apple pie
breakfast_burrito:Burrito|Shawarma wrap
bruschetta:Garlic bread
caesar_salad:Caesar salad|Salad
cannoli:Pudding|Cookies|Konafa|Doughnut
caprese_salad:Greek salad|Mozzarella|Tomato
carrot_cake:Cake|Cheesecake
ceviche:Sashimi|Shrimp|Greek salad
cheese_plate:Cheese (cheddar)
cheesecake:Cheesecake|Cake
chicken_curry:Curry
chicken_quesadilla:Burrito
chicken_wings:Fried chicken
chocolate_cake:Brownie|Cake
chocolate_mousse:Pudding|Brownie
churros:Doughnut
clam_chowder:Creamy soup|Soup
club_sandwich:Sandwich
crab_cakes:Kofta|Fried fish|Falafel (taameya)
creme_brulee:Pudding
croque_madame:Sandwich|Eggs
cup_cakes:Cake
deviled_eggs:Eggs
donuts:Doughnut
dumplings:Dumplings
edamame:Edamame
eggs_benedict:Eggs
falafel:Falafel (taameya)
filet_mignon:Beef steak
fish_and_chips:Fried fish|French fries
french_fries:French fries
french_onion_soup:Soup|Creamy soup
french_toast:Pancakes
fried_calamari:Calamari
fried_rice:Fried rice
frozen_yogurt:Ice cream
garlic_bread:Garlic bread
gnocchi:Pasta with cream sauce
greek_salad:Greek salad|Salad
grilled_cheese_sandwich:Sandwich
grilled_salmon:Salmon
guacamole:Guacamole
gyoza:Dumplings
hamburger:Burger
hot_and_sour_soup:Soup|Creamy soup
hot_dog:Hot dog
huevos_rancheros:Shakshuka|Eggs
hummus:Hummus
ice_cream:Ice cream
lasagna:Lasagne
macaroni_and_cheese:Macaroni and cheese
macarons:Cookies
miso_soup:Soup|Creamy soup
nachos:Nachos
omelette:Omelette
onion_rings:Onion rings
pad_thai:Noodles
paella:Fried rice
pancakes:Pancakes
pho:Ramen|Soup
pizza:Pizza
pork_chop:Pork
prime_rib:Beef steak|Beef
pulled_pork_sandwich:Sandwich|Burger|Pork
ramen:Ramen
ravioli:Dumplings
red_velvet_cake:Cake
risotto:Risotto
samosa:Samosa
sashimi:Sashimi
shrimp_and_grits:Shrimp|Risotto
spaghetti_bolognese:Pasta with meat sauce
spaghetti_carbonara:Pasta with cream sauce
spring_rolls:Spring rolls
steak:Beef steak
strawberry_shortcake:Cake|Strawberries|Cheesecake
sushi:Sushi
tacos:Tacos
tuna_tartare:Sashimi
waffles:Pancakes'''.split('\n'))
M={k:v.split('|') for k,v in M.items()}
