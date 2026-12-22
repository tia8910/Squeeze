"""Nutrition5k ingredient names, and the scan's foods that count as naming them right."""
import csv,collections
R='''chicken:Chicken breast|Chicken thigh|Turkey breast|Pork
chicken breast:Chicken breast|Turkey breast|Pork
chicken thighs:Chicken thigh|Chicken breast
almonds:Almonds
berries:Berries|Strawberries
blueberries:Berries
raspberries:Berries|Strawberries
blackberries:Berries
strawberries:Strawberries|Berries
white rice:Rice (cooked)|Rice with vermicelli|Fried rice
brown rice:Brown rice (cooked)|Rice (cooked)|Quinoa (cooked)|Fried rice
country rice:Brown rice (cooked)|Rice (cooked)|Quinoa (cooked)
pineapple:Pineapple
broccoli:Broccoli
egg whites:Egg whites|Eggs|White cheese (feta)|Omelette|Tofu (firm)
wheat berry:Quinoa (cooked)|Brown rice (cooked)|Couscous (cooked)
millet:Quinoa (cooked)|Couscous (cooked)|Brown rice (cooked)
quinoa:Quinoa (cooked)|Couscous (cooked)|Brown rice (cooked)
corn on the cob:Sweet corn
sweet potato:Sweet potato
yam:Sweet potato|Potatoes
cauliflower:Cauliflower
cheese pizza:Pizza
pizza:Pizza
bacon:Bacon
turkey bacon:Bacon
cantaloupe:Melon
honeydew melons:Melon
caesar salad:Caesar salad|Salad
pork:Pork|Chicken breast|Beef|Beef steak
fish:White fish (cod)|Salmon|Fried fish
salmon:Salmon|White fish (cod)
apple:Apple
green beans:Green beans
scrambled eggs:Omelette|Eggs
olives:Olives
beef:Beef|Beef steak|Minced beef|Lamb
steak:Beef steak|Beef|Lamb
greek yogurt:Greek yogurt (0%)
grapes:Grapes
eggs:Eggs|Omelette
sausage:Sausage
squash:Courgette|Sweet potato
zucchini:Courgette
roasted potatoes:Potatoes
potatoes:Potatoes
brussels sprouts:Brussels sprouts
ground turkey:Minced beef|Turkey breast
watermelon:Watermelon
pears:Pear|Apple
bagels:Bagel
lentils:Lentils (cooked)
chickpeas:Chickpeas (cooked)
tofu:Tofu (firm)
carrot:Carrots
cherry tomatoes:Tomato
tomatoes:Tomato
cucumbers:Cucumber
celery:Cucumber
bell peppers:Bell pepper
mushroom:Mushrooms
cabbage:Cabbage
mixed greens:Salad
arugula:Salad
lettuce:Salad
kale:Salad|Spinach
spinach (raw):Salad|Spinach
spinach (cooked):Spinach
chard:Spinach|Salad
bok choy:Spinach|Salad
mustard greens:Spinach|Salad
avocado:Avocado
orange:Orange
oranges:Orange
tangerine:Orange
banana:Banana
french fries:French fries
pasta:White pasta (cooked)|Pasta with meat sauce
granola:Granola
walnuts:Walnuts|Almonds
fried rice:Fried rice
hash browns:Potatoes|French fries
beets:Beetroot'''
R={l.split(':')[0]:l.split(':')[1].split('|') for l in R.split('\n')}
