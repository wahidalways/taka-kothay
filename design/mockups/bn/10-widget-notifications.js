// Bangla for 10-widget-notifications.html: keys are the English text of one text node, spaces collapsed
// Android's own text (status bar, shade clock, lock screen, notification headers) uses the phone's Bangla;
// the SMS and its quoted words stay as received.
MOCK.bnKeep(['Chillox', 'Shwapno', 'Link3', '01800•••000', 'You have received Tk 5,000', '"bKash"']);
MOCK.bn({
  // widget
  'Cash': 'ক্যাশ',
  'Safe today': 'আজ খরচ করতে পারেন',
  'a day': 'দিনে',
  'Payday': 'বেতনের দিন',
  ', in 4 days': ', আর ৪ দিন',
  'Spent this cycle Tk 39,960': '২৫ নভে থেকে খরচ ৳39,960',
  '≈ 700 left': '≈ 700 থাকবে',
  '4 days': '৪ দিন',
  'to payday': 'পরে বেতন',
  '4 days to payday': '৪ দিন পরে বেতন',
  // widget states
  'Running short': 'টান পড়বে',
  // the running-short line is written both ways in the page: the Bangla order differs
  'Payday Thu 24 Dec': 'বেতনের দিন বৃহস্পতি ২৪ ডিসে',
  'Salary late': 'বেতন দেরিতে',
  'Payday was Thu 24 Dec': 'বেতনের দিন ছিল বৃহস্পতি ২৪ ডিসে',
  'Salary not arrived yet': 'বেতন এখনো আসেনি',
  'Free to spend now': 'এখন খরচ করতে পারেন',
  '1 day late': '১ দিন দেরি',
  // notification headers: Android's
  'Taka Kothay · now': 'টাকা কোথায় · এখন',
  'Taka Kothay · 1:30 pm': 'টাকা কোথায় · দুপুর ১:৩০',
  'Taka Kothay · 11:15 am': 'টাকা কোথায় · সকাল ১১:১৫',
  'Taka Kothay · 9:00 am': 'টাকা কোথায় · সকাল ৯:০০',
  'Taka Kothay · 8:12 pm': 'টাকা কোথায় · রাত ৮:১২',
  'Messages · 1:30 pm': 'মেসেজ · দুপুর ১:৩০',
  // payments
  'Tk 350 to Chillox': 'Chillox-এ ৳350 পেমেন্ট',
  'bKash, a new shop. Which category? Tap here for all of them': 'বিকাশ, নতুন দোকান। কোন ক্যাটাগরি? সব ক্যাটাগরি দেখতে এখানে ট্যাপ করুন।',
  'Food': 'খাবার',
  'Groceries': 'বাজার',
  'Shopping': 'কেনাকাটা',
  'Tk 640 to Shwapno': 'Shwapno-তে ৳640 পেমেন্ট',
  'Groceries, bKash balance': 'বাজার, বিকাশ ব্যালেন্স',
  // warnings
  'Careful: this looks like a fake bKash SMS': 'সাবধান: এটা বিকাশের ভুয়া এসএমএস মনে হচ্ছে',
  '"You have received Tk 5,000" came from 01800•••000, a phone number. Real bKash SMS come from "bKash". No entry was made.': '"You have received Tk 5,000" এসেছে 01800•••000 থেকে, এটা একটা ফোন নম্বর। বিকাশের আসল এসএমএস আসে "bKash" নামে। কোনো লেনদেন যোগ হয়নি।',
  'Show the SMS': 'এসএমএসটি দেখুন',
  'You might run short before payday': 'বেতনের আগে টান পড়তে পারে',
  'At your pace you\'d run out Wed night,': 'এভাবে চললে বুধবার রাতে টাকা শেষ হয়ে যাবে,',
  'about Tk 1,150 short': 'প্রায় ৳1,150 কম পড়বে',
  '. Tk 1,512 a day keeps you safe.': '। দিনে ৳1,512 খরচ করলে আর টান পড়বে না।',
  'Link3, Tk 1,050, due Tue 22 Dec': 'Link3 বিল ৳1,050, মঙ্গল ২২ ডিসে দিতে হবে',
  'It\'s marked paid by itself when the SMS comes.': 'এসএমএস এলে নিজে থেকেই দেওয়া হয়েছে বলে ধরা হবে।',
  'Mark paid': 'দিয়েছি',
  ', and every Chillox payment from now on': ', এখন থেকে Chillox-এর সব পেমেন্টও',
  'Link3, Tk 1,050, marked paid': 'Link3 বিল ৳1,050 দেওয়া হয়েছে',
  // quiet ones
  'Groceries at 80% of its budget': 'বাজারের বাজেটের ৮০% খরচ হয়ে গেছে',
  'Tk 6,400 of Tk 8,000, with 5 days to go.': '৳8,000-এর মধ্যে ৳6,400, আর ৫ দিন বাকি।',
  'Last week Tk 7,850': 'গত সপ্তাহে খরচ ৳7,850',
  'Most on Food, Tk 2,140. Payday in 6 days.': 'সবচেয়ে বেশি খাবারে, ৳2,140। বেতন আর ৬ দিন পরে।',
  // lock screen: Android's date
  'Sunday, 20 December': 'রবিবার, ২০ ডিসেম্বর',
  'Careful: possible fake SMS': 'সাবধান: ভুয়া এসএমএস হতে পারে',
  'Payment captured': 'পেমেন্ট যোগ হয়েছে',
  // daily cost question (R64, 21 Dec); its name was typed by the person, so it stays
  'Taka Kothay · 9:00 pm': 'টাকা কোথায় · রাত ৯:০০',
  'Office transport, Tk 150 today?': 'Office transport, আজ ৳১৫০?',
  'Yes': 'হ্যাঁ', 'Change': 'বদলান', 'Not today': 'আজ না',
  'added': 'যোগ হয়েছে',
  'Office transport, not today. Nothing added': 'Office transport, আজ না। কিছু যোগ হয়নি',
  'Office transport today': 'Office transport, আজ',
  'Save Tk 150': '৳১৫০ সেভ করুন',
});
MOCK.bnKeep(['Office transport']);
