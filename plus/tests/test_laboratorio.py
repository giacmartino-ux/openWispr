from laboratorio import delta,report
def check():
    assert delta('Ciao, tu.', 'Ciao tu?')['segni']==2
    assert delta('È vero.', 'È\nvero.')['righe']==1
    assert delta('Ciao','ciao')['maiuscole']==1
    assert delta('Per grazie','Per Grazia')['parole']==1
    r=dict(profile='Voce locale · Polish locale',result='Come stai.',corrected='Come stai?',timeMs=1797803155701)
    assert report([r])['terne']==0
    d=report([dict(r,rating=4,labResults=dict(online='Come stai?',ibrida='Come stai.',offline='come stai.'))])
    assert d['online rispetto a ibrida']['vince']==1 and d['descrittivo']['offline']['gradimento']==4
    assert d['ibrida rispetto a offline']['risparmio_per100']==50
    v=report([dict(r,labRatings=dict(offline=0,ibrida=8,online=10))])
    assert v['voti_stessi_brani_0_10']=={'testi':1,'medie':{'offline':0,'ibrida':8,'online':10}}
if __name__=='__main__':check()
