import qrcode, arabic_reshaper
from bidi.algorithm import get_display
from reportlab.lib.pagesizes import A5
from reportlab.pdfgen import canvas
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.utils import ImageReader
F='/workspace/work/ashgan-haram/android-native/app/src/main/res/font/'
pdfmetrics.registerFont(TTFont('VB',F+'vazirmatn_bold.ttf')); pdfmetrics.registerFont(TTFont('VR',F+'vazirmatn_regular.ttf'))
def ar(s): return get_display(arabic_reshaper.reshape(s))
URL='https://github.com/lfrydwny437-pixel/ashgan-haram/releases/latest'
W,H=A5
c=canvas.Canvas('flyer_A5_ar.pdf',pagesize=A5)
c.setTitle('Ashgan Haram — A5 flyer (Arabic)')
c.setFillColorRGB(0.04,0.035,0.03); c.rect(0,0,W,H,fill=1,stroke=0)
gold=(0.79,0.60,0.26); cream=(0.96,0.92,0.84)
c.setStrokeColorRGB(*gold); c.setLineWidth(2); c.roundRect(14,14,W-28,H-28,14,stroke=1,fill=0)
c.setFillColorRGB(*gold); c.setFont('VB',30); c.drawCentredString(W/2,H-70,ar('عشّاق الحرم'))
c.setFillColorRGB(*cream); c.setFont('VR',14); c.drawCentredString(W/2,H-96,ar('دليل الزائر الذي يعمل دون إنترنت'))
lines=['خريطة العراق كاملة والتوجيه مشيًا','رسائل وطلب مساعدة من هاتف لهاتف بلا شريحة','القافلة: مكان اللقاء والتفقّد ورادار الرفيق','القرآن والزيارات وأوقات الصلاة والقبلة','مجاني • بلا حساب • بلا إعلانات • عربي/فارسي/إنجليزي']
y=H-135; c.setFont('VR',12.5)
for l in lines:
    c.setFillColorRGB(*gold); c.circle(W-52,y+4,3,fill=1,stroke=0)
    c.setFillColorRGB(*cream); c.drawRightString(W-62,y,ar(l)); y-=24
q=qrcode.QRCode(border=2,box_size=10); q.add_data(URL); q.make(fit=True)
img=q.make_image(fill_color='black',back_color='white').convert('RGB')
s=190; x=(W-s)/2; qy=y-s-14
c.setFillColorRGB(1,1,1); c.roundRect(x-8,qy-8,s+16,s+16,10,fill=1,stroke=0)
c.drawImage(ImageReader(img),x,qy,s,s)
c.setFillColorRGB(*gold); c.setFont('VB',14); c.drawCentredString(W/2,qy-32,ar('امسح الرمز للتنزيل'))
c.setFillColorRGB(*cream); c.setFont('VR',11); c.drawCentredString(W/2,qy-52,ar('بلا إنترنت؟ خذه من هاتف صديقك: من الإعدادات اختر «شارك التطبيق»'))
c.setFont('VR',7.5); c.setFillColorRGB(0.6,0.56,0.5); c.drawCentredString(W/2,30,URL)
c.showPage(); c.save()
