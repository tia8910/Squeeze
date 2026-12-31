export NODE_PATH=$(npm root -g); timeout 110 node shot.js at $1; python3 -c "
from PIL import Image
T='$1'.split(','); n=(len(T)+4)//5
c=Image.new('RGB',(2000,712*n))
for k,t in enumerate(T): c.paste(Image.open(f'at_{float(t):g}.jpg').resize((400,711)),(k%5*400,k//5*712))
c.save('t/s.jpg')"
