- include concise logging for the individual scraping jobs

- remove deprecated "reality scraper" from email templates


- build new modules:
https://www.ceskereality.cz/pronajem/byty/hlavni-mesto-praha/nejlevnejsi/
https://www.hledambyt.cz/pronajem/byty/praha/
https://www.ulovdomov.cz/
https://realitymix.cz/vyhledavani/praha/pronajem-bytu.html
https://www.annonce.cz/byty-k-pronajmu.html?nabidkovy=0
https://www.xplace.cz/hledat-pronajem-praha/


- making the requests more efficient, implement concurrency where possible (reality idnes for example where we need to go through the pagination) also we will need to track:
* how old the apartments are we want only new ones - so after first job is finished the reality idnes scraper doesn't need to paginate, page 1 is enough similarly to other scrapers

