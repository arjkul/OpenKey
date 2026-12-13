package com.example.ime

/**
 * Compact, frequency-ordered built-in English lexicon for 100% on-device swipe-to-type decoding.
 * Words earlier in the list receive a higher language-model prior when swipe paths are ambiguous.
 */
object SwipeLexicon {

    val wordsWithRank: List<Pair<String, Int>> by lazy {
        RAW_WORDS
            .splitToSequence(' ', '\n', '\t')
            .map { it.trim().lowercase() }
            .filter { it.length >= 2 && it.all { ch -> ch in 'a'..'z' } }
            .distinct()
            .mapIndexed { index, word -> word to index }
            .toList()
    }

    private val RAW_WORDS = """
        the be to of and in that have it for not on with he as you do at this but his by from they we
        say her she or an will my one all would there their what so up out if about who get which go me
        when make can like time no just him know take people into year your good some could them see
        other than then now look only come its over think also back after use two how our work first
        well way even new want because any these give day most us are was were been has had did does
        is am yes yeah yep no nope ok okay hey hi hello thanks thank please sorry sure great awesome
        nice cool love hate need feel seem try leave call keep let begin help talk turn start show
        hear play run move live believe bring happen write provide sit stand lose pay meet include
        continue set learn change lead understand watch follow stop create speak read allow add spend
        grow open walk win offer remember consider appear buy wait serve die send expect build stay
        fall cut reach kill remain suggest raise pass sell require report decide pull break pick
        wear catch throw check find tell ask work seem feel try leave put mean become hold bring
        happen must should might could would shall may going gonna wanna gotta doing being having
        making taking coming seeing getting giving finding thinking telling asking working calling
        trying needing feeling leaving putting keeping letting starting showing hearing playing
        running moving living bringing writing sitting standing losing paying meeting learning
        changing watching following stopping speaking reading adding spending growing opening walking
        waiting sending building staying falling cutting reaching pulling breaking picking catching
        throwing checking looking wanting using knowing saying going coming seeing taking getting

        time person year way day thing man world life hand part child eye woman place work week case
        point government company number group problem fact home water room mother area money story
        month lot right study book job word business issue side kind head house service friend father
        power hour game line end member law car city community name president team minute idea kid
        body information back parent face others level office door health art war history party result
        morning reason research girl guy moment air teacher force education foot boy age policy
        process music market sense nation plan college interest death experience effect use class
        control care field development role effort rate heart drug show leader light voice wife whole
        police mind finally pull return free military price report less according decision explain
        son hope develop view relationship carry town road drive arm true federal break difference
        thank receive value international building action full model join season society tax director
        position player agree especially record pick wear paper special space ground form support
        event official whose matter everyone center couple site project hit base activity star table
        court produce eat teach oil half situation easy cost industry figure street image itself phone
        either data cover quite picture clear practice piece land recent describe product doctor wall
        patient worker news test movie north simply third technology catch step baby computer type
        attention draw film tree source red nearly organization choose cause hair window difficult
        listen chance energy period course summer less realize hundred available plant likely
        opportunity term short letter condition choice single rule daughter administration south
        husband congress floor campaign material population economy medical hospital church close
        thousand risk current fire future wrong involve defense anyone increase security bank myself
        certainly west sport board seek per subject officer private rest behavior deal performance
        fight throw top quickly past goal bed order author fill represent focus foreign drop blood
        upon agency push nature color store reduce sound note fine before near movement page enter
        share common poor natural race concern series significant similar hot language usually
        response dead rise animal factor decade article shoot east save seven artist away scene stock
        career despite central eight thus treatment beyond happy exactly protect approach lie size dog
        fund serious occur media ready sign thought list individual simple quality pressure accept
        answer resource identify left meeting determine prepare disease whatever success argue cup
        particularly amount ability staff recognize indicate character growth loss degree wonder
        attack herself region television box training pretty trade election everybody physical lay
        general feeling standard bill message fail outside arrive analysis benefit name sex forward
        lawyer present section environmental glass skill sister PM professor operation financial crime
        stage compare authority miss design sort act ten knowledge gun station blue state strategy
        little clearly discuss indeed force truth song example democratic check environment leg dark
        public various rather laugh guess executive set study prove hang entire rock forget claim
        remove manager enjoy network legal religious cold form final main science green memory card
        above seat cell establish nice trial expert spring firm democrat radio visit management avoid
        imagine tonight huge ball finish yourself theory impact respond statement maintain charge
        popular traditional onto reveal direction weapon employee cultural contain peace pain apply
        measure wide shake fly interview manage chair fish camera structure politics perform bit
        weight suddenly discover candidate production treat trip evening affect inside conference
        unit style adult worry range mention deep edge specific writer trouble necessary throughout
        challenge fear shoulder institution middle sea dream bar beautiful property instead improve
        stuff detail method somebody magazine hotel soldier reflect heavy sexual bag heat marriage
        tough sing surface purpose exist pattern whom skin agent owner machine gas down ahead
        generation commercial address cancer item reality coach Mrs yard beat violence total tend
        investment discussion finger garden notice collection modern task partner positive civil
        kitchen consumer shot budget wish painting scientist safe agreement capital mouth nor victim
        newspaper instead threat responsibility smile attorney score account interesting audience rich
        dinner vote western relate travel debate prevent citizen majority none front born admit senior
        assume wind key professional mission fast alone customer suffer speech successful option
        participant southern fresh eventually forest video global senate reform access restaurant
        judge publish relation release bird opinion credit critical corner concerned recall version
        stare safety effective neighborhood original troop income directly hurt species immediately
        track basic strike sky freedom absolutely plane nobody achieve object attitude labor refer
        client concept powerful perfect nine therefore conduct announce conversation examine touch
        please attend completely variety sleep turn involved investigation nuclear researcher press
        conflict spirit experience replace British encourage argument camp brain feature afternoon
        weekend dozen possibility insurance department battle beginning date generally African sorry
        crisis complete fan stick define easily hole element vision status normal Chinese ship
        solution stone slowly scale university introduce driver attempt park spot lack ice boat drink
        sun distance wood handle truck mountain survey supposed tradition winter village Soviet refuse
        sales roll communication run screen gain resident hide gold club future farm potential
        increase middle European presence independent district shape reader contract crowd Christian
        express apartment willing strength previous band obviously horse interested target prison ride
        guard terms demand reporter deliver text share tool wild vehicle observe flight inside
        facility understanding average emerge advantage quick light leadership earn pound basis
        bright guest sample contribute tiny block protection settle feed collect additional highly
        identity title mostly lesson faith river promote living count unless marry tomorrow technique
        path shop folk order principle survive lift border competition jump gather limit fit claim cry
        equipment worth associate critic warm aspect result insist failure annual French Christmas
        comment responsible affair procedure regular spread chairman baseball soft ignore egg measure
        belief demonstrate anybody murder gift religion review editor past coffee document speed
        cross anyway youth wave move noise grass hat muscle closely mail woods desk search party
        handle weather quick brown fox jumps over lazy dog

        message messages messaging reply replying chat chatting text texting send sending sent
        email emails gmail inbox mail address browser chrome search searching url link website web
        phone mobile android pixel samsung iphone tablet laptop desktop computer keyboard keyboards
        keypad qwerty swipe swiping glide typing type typed voice speech audio mic microphone record
        recording transcribe transcription model models local offline privacy private open source
        github repo code coding build building debug release app apps update updated install installed
        download downloaded downloading settings setting theme dark light material color colors
        screen display button buttons tap tapping hold holding press pressing long short space
        spacebar enter return done next back backspace delete deleting undo redo copy paste cut
        select clear save saved edit editing share shared sharing friend friends family mom dad
        brother sister wife husband kids home house office work working meeting meetings call calling
        zoom slack teams calendar schedule today tonight tomorrow yesterday morning afternoon evening
        night weekend monday tuesday wednesday thursday friday saturday sunday january february march
        april may june july august september october november december

        great good better best bad worse worst big bigger biggest small smaller smallest fast faster
        fastest slow slower slowest high higher highest low lower lowest early earlier late later
        soon sooner soonest quick quicker quickly easy easier easily hard harder difficult simple
        clean clear fresh smart clever funny happy glad excited proud calm tired busy bored hungry
        thirsty sick healthy strong weak warm cool cold hot sunny rainy cloudy snowy windy loud quiet
        bright dark heavy light soft smooth rough sharp flat round square straight curved empty full
        ready done finished complete broken fixed working helpful useful important urgent critical
        special normal regular standard custom default auto manual active passive online offline
        public private secure safe free paid cheap expensive worth real fake true false right wrong
        exact close near far here there everywhere nowhere somewhere anywhere always never often
        sometimes usually rarely already still yet soon later now then again once twice maybe perhaps
        probably definitely certainly actually basically honestly literally seriously totally really
        very super pretty quite almost enough too much many few several couple every each both either
        neither other another same different such own self

        about above across after again against almost alone along already also although always among
        around away back because before behind below beneath beside between beyond both during either
        enough especially even ever every everyone everything everywhere except finally first forward
        from further however inside instead into itself just later least less maybe meanwhile might
        moreover mostly neither never nevertheless nothing nowhere often once onto otherwise outside
        perhaps please rather really recently second seldom several should since somehow someone
        something sometimes somewhere soon still suddenly therefore though through throughout today
        together tomorrow tonight toward towards under unless until upon usually versus very whether
        while within without yesterday

        cant dont didnt doesnt wont wouldnt shouldnt couldnt wasnt werent havent hasnt hadnt isnt
        arent youre theyre were ive youve weve theyve ill youll hell shell well theyll im hes shes
        thats whats whos heres theres lets
        haha hahaha lol lmao omg btw idk tbh imo asap fyi thx ty np gg brb ttyl
        coffee lunch dinner breakfast pizza burger sushi pasta salad snack water tea beer wine cake
        flight hotel train uber taxi airport traffic parking drive driving walk walking gym workout
        run running movie show music song podcast book game sports football basketball soccer tennis
        weather rain snow sun beach park hike travel trip vacation holiday birthday party wedding
        doctor dentist pharmacy grocery store market bank gym school class exam homework study
        password login account username profile photo video camera gallery file folder folder
        document pdf note notes reminder alarm timer clock calculator math number numbers percent
        dollar dollars price cost total budget invoice receipt order delivery package tracking
        thanksgiving halloween easter summer winter spring autumn fall
        welcome congrats congratulations goodbye bye cya cheers sorry pardon excuse
        question questions answer answers help helpful issue issues bug bugs fix fixed feature
        features version update upgrade download upload sync backup restore export import
        awesome amazing fantastic wonderful brilliant excellent superb terrific lovely sweet
        perfect ideal solid smooth crisp clean sharp sleek modern minimal native
        hello world quick brown fox
    """.trimIndent()
}
