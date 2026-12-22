package com.github.qlefevre.sp2pp.xstream;

import java.util.List;
import java.util.Map;

import com.github.qlefevre.sp2pp.model.Account;
import com.github.qlefevre.sp2pp.model.Security;
import com.thoughtworks.xstream.converters.Converter;
import com.thoughtworks.xstream.converters.ConverterLookup;
import com.thoughtworks.xstream.core.ReferenceByIdMarshaller;
import com.thoughtworks.xstream.io.HierarchicalStreamWriter;
import com.thoughtworks.xstream.io.path.Path;
import com.thoughtworks.xstream.mapper.Mapper;

/**
 * Écrit chaque objet une seule fois avec un identifiant (id), puis le désigne par cet identifiant (reference). C'est
 * indispensable : portefeuilles, comptes et opérations se référencent mutuellement.
 * <p>
 * Portfolio Performance reconnaît ce format à la présence de l'attribut id sur la balise client.
 */
public class CustomReferenceByIdMarshaller extends ReferenceByIdMarshaller {

    public CustomReferenceByIdMarshaller(HierarchicalStreamWriter writer, ConverterLookup converterLookup,
            Mapper mapper) {
        super(writer, converterLookup, mapper);
    }

    public void convert(Object item, Converter converter) {
         if (item instanceof List || item instanceof Map) {
            // Les listes et les maps n'ont pas d'identifiant : elles sont toujours écrites en entier
            converter.marshal(item, writer, this);
        } else {
            super.convert(item, converter);
        }

    }

    /**
     * Identifiant écrit dans le XML : ISIN pour un titre, nom du contrat pour un compte, sinon un numéro automatique. Il
     * doit être unique dans tout le fichier.
     */
    @Override
    protected Object createReferenceKey(Path currentPath, Object item) {
        if (item instanceof Security) {
            return ((Security) item).getIsin();
        } else if (item instanceof Account) {
            return ((Account) item).getId();
        }

        return super.createReferenceKey(currentPath, item);
    }

}
