/*
 * Copyright © Région Nord Pas de Calais-Picardie,  Département 91, Région Aquitaine-Limousin-Poitou-Charentes, 2016.
 *
 * This file is part of OPEN ENT NG. OPEN ENT NG is a versatile ENT Project based on the JVM and ENT Core Project.
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation (version 3 of the License).
 *
 * For the sake of explanation, any module that communicate over native
 * Web protocols, such as HTTP, with OPEN ENT NG is outside the scope of this
 * license and could be license under its own terms. This is merely considered
 * normal use of OPEN ENT NG, and does not fall under the heading of "covered work".
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package net.atos.entng.wiki;

import fr.wseduc.transformer.ContentTransformerFactoryProvider;
import fr.wseduc.transformer.IContentTransformerClient;
import fr.wseduc.webutils.collections.SharedDataHelper;
import io.vertx.core.Future;
import io.vertx.core.Promise;
import io.vertx.core.eventbus.MessageConsumer;
import io.vertx.core.json.JsonObject;
import net.atos.entng.wiki.broker.AIWikiGeneratorListenerImpl;
import net.atos.entng.wiki.config.WikiConfig;
import net.atos.entng.wiki.controllers.WikiController;
import net.atos.entng.wiki.explorer.WikiExplorerPlugin;
import net.atos.entng.wiki.h5p.DefaultH5PHostStore;
import net.atos.entng.wiki.h5p.H5PHostBrokerListenerImpl;
import net.atos.entng.wiki.h5p.H5PHostService;
import net.atos.entng.wiki.h5p.H5PHostStore;
import net.atos.entng.wiki.h5p.H5PReferences;
import net.atos.entng.wiki.h5p.H5PReferencesRepositoryEvents;
import net.atos.entng.wiki.h5p.NatsH5PReferences;
import net.atos.entng.wiki.listeners.ResourceBrokerListenerImpl;
import net.atos.entng.wiki.service.WikiRepositoryEvents;
import net.atos.entng.wiki.service.WikiSearchingEvents;

import java.util.*;
import java.util.stream.Collectors;

import net.atos.entng.wiki.service.WikiService;
import net.atos.entng.wiki.service.WikiServiceMongoImpl;
import org.entcore.broker.api.ENTBrokerListener;
import org.entcore.broker.api.utils.AddressParameter;
import org.entcore.broker.api.utils.BrokerProxyUtils;
import org.entcore.common.audience.AudienceHelper;
import org.entcore.common.bus.WorkspaceHelper;
import org.entcore.common.editor.ContentTransformerEventRecorderFactory;
import org.entcore.common.editor.IContentTransformerEventRecorder;
import org.entcore.common.explorer.IExplorerPluginClient;
import org.entcore.common.explorer.impl.ExplorerRepositoryEvents;
import org.entcore.common.http.BaseServer;
import org.entcore.common.http.filter.ShareAndOwner;
import org.entcore.common.mongodb.MongoDbConf;
import org.entcore.common.resources.ResourceBrokerRepositoryEvents;
import org.entcore.common.service.impl.MongoDbSearchService;
import org.entcore.common.share.ShareService;
import org.entcore.common.share.impl.ShareBrokerListenerImpl;
import org.entcore.common.storage.StorageFactory;
import org.entcore.common.storage.impl.MongoDBApplicationStorage;
import org.entcore.common.user.RepositoryEvents;

import static java.util.Optional.empty;

public class Wiki extends BaseServer {
    public static final String APPLICATION = "wiki";
    public static final String WIKI_TYPE = "wiki";

    public static final String WIKI_GEN_CONFIG_KEY = "wiki-gen";

	public static final String WIKI_COLLECTION = "wiki";
	public static final String REVISIONS_COLLECTION = "wikiRevisions";
    public static final String DOCUMENTS_COLLECTION = "documents";

    public static final String PDF_CONTENT_TYPE = "application/pdf";

    /** Milliseconds to wait for the H5P service when telling it where its activities are used. */
    private static final long H5P_REFERENCES_TIMEOUT = 10000L;

	private WikiExplorerPlugin plugin;

	private MessageConsumer<Object> audienceRightChecker;

    private final List<ENTBrokerListener> listeners = new ArrayList<>();

	@Override
    public void start(Promise<Void> startPromise) throws Exception {
        final Promise<Void> promise = Promise.promise();
        super.start(promise);
        listeners.clear();
        promise.future()
            .compose(init -> SharedDataHelper.getInstance().getLocalMulti("server", "content-transformer"))
            .compose(configMap ->
                StorageFactory.build(vertx, config, new MongoDBApplicationStorage(DOCUMENTS_COLLECTION, Wiki.class.getSimpleName()))
                    .compose(storageFactory ->
                        StorageFactory.build(vertx, config.getJsonObject(WIKI_GEN_CONFIG_KEY))
                            .compose(wikiGenStorageFactory ->
                                initWiki(configMap, storageFactory, wikiGenStorageFactory)
                            )
                    )
            )
            .onComplete(startPromise);
    }

	public Future<Void> initWiki(final Map<String, Object> wikiConfigMap, StorageFactory workspaceStorage,  StorageFactory wikiGenStorage){

		WikiConfig wikiConfig = new WikiConfig(config);
        WorkspaceHelper workspaceHelper = new WorkspaceHelper(vertx.eventBus(), workspaceStorage.getStorage());

		// Where the H5P activities embedded in pages are used, told to the H5P service (edifice-h5p)
		final H5PReferences h5pReferences = isH5PBrokerEnabled()
				? new NatsH5PReferences(vertx, config.getLong("h5p-references-timeout", H5P_REFERENCES_TIMEOUT))
				: H5PReferences.NOOP;

		// Set Explorer Plugin
        final IExplorerPluginClient mainClient = IExplorerPluginClient.withBus(vertx, APPLICATION, WIKI_TYPE);
		final Map<String, IExplorerPluginClient> pluginClientPerCollection = new HashMap<>();
        pluginClientPerCollection.put(WIKI_COLLECTION, mainClient);
		
        // Set Repository Events
		final RepositoryEvents explorerRepository = new ExplorerRepositoryEvents(new WikiRepositoryEvents(vertx), pluginClientPerCollection, mainClient);
		final RepositoryEvents resourceRepository = new ResourceBrokerRepositoryEvents(explorerRepository, vertx, APPLICATION, WIKI_TYPE);
        setRepositoryEvents(new H5PReferencesRepositoryEvents(resourceRepository, h5pReferences, WIKI_COLLECTION));
		
        // Set Searching Events
        if (config.getBoolean("searching-event", true)) {
			setSearchingEvents(new WikiSearchingEvents(new MongoDbSearchService(WIKI_COLLECTION)));
		}

		// Tiptap Transformer
		ContentTransformerFactoryProvider.init(vertx);
		final JsonObject contentTransformerConfig = this.getContentTransformerConfig((String) wikiConfigMap.get("content-transformer")).orElse(null);
		final IContentTransformerClient contentTransformerClient = ContentTransformerFactoryProvider.getFactory("wiki", contentTransformerConfig).create();
		final IContentTransformerEventRecorder contentTransformerEventRecorder = new ContentTransformerEventRecorderFactory("wiki", contentTransformerConfig).create();

        return WikiExplorerPlugin.create(securedActions, h5pReferences).compose(p -> {
            this.plugin = p;

            // Audience Helper
            AudienceHelper audienceHelper = new AudienceHelper(vertx);

            final String platformId = config.getString("platform-name", "unnamed-pf");
            // Pass the Explorer plugin, the Tiptap transformer and the event recorder to the Wiki Service
            WikiService wikiService = new WikiServiceMongoImpl(vertx, platformId, WIKI_COLLECTION, this.plugin,
                contentTransformerClient, contentTransformerEventRecorder, audienceHelper, workspaceHelper, wikiGenStorage.getStorage(),
                h5pReferences);

            // Add Wiki Controller
            final WikiController wikiController = new WikiController(WIKI_COLLECTION, wikiConfig, this.plugin, wikiService);
            addController(wikiController);

            // Set Mongo Collection
            MongoDbConf.getInstance().setCollection(WIKI_COLLECTION);

            setDefaultResourceFilter(new ShareAndOwner());

            // Start Explorer plugin
            this.plugin.start();

            audienceRightChecker = audienceHelper.listenForRightsCheck("wiki", "page", wikiService);
            // add broker listener for workspace resources
            BrokerProxyUtils.addBrokerProxy(new ResourceBrokerListenerImpl(), vertx, new AddressParameter("application", "wiki"));
            // add broker listener for share service
            final ShareService shareService = this.plugin.createShareService(new HashMap<>());
            BrokerProxyUtils.addBrokerProxy(new ShareBrokerListenerImpl(this.securedActions, shareService), vertx, new AddressParameter("application", "wiki"));
            // add broker listener for wiki ai service
            listeners.add(new AIWikiGeneratorListenerImpl(vertx, platformId, wikiService));
            // add broker listener for the rights of the H5P service on the activities of wiki pages
            if (isH5PBrokerEnabled()) {
                final H5PHostStore h5pHostStore = new DefaultH5PHostStore(WIKI_COLLECTION, this.plugin.getSecuredActions());
                listeners.add(new H5PHostBrokerListenerImpl(vertx, new H5PHostService(h5pHostStore)));
            }
            List<Future<Void>> futureListeners = listeners.stream().map(ENTBrokerListener::start).collect(Collectors.toList());
            return Future.all(futureListeners).mapEmpty();
        });
    }

    /**
     * H5P activities in wiki pages talk to the H5P service (edifice-h5p) over NATS: off when the
     * broker is disabled, or with {@code "h5p-enabled": false} on platforms without that service.
     */
    private boolean isH5PBrokerEnabled() {
        return config.getBoolean("broker-enabled", true) && config.getBoolean("h5p-enabled", true);
    }

    private Optional<JsonObject> getContentTransformerConfig(final String contentTransformerRawConfig) {
		final Optional<JsonObject> contentTransformerConfig;
		if(contentTransformerRawConfig == null) {
			contentTransformerConfig = empty();
		} else {
			contentTransformerConfig = Optional.of(new JsonObject(contentTransformerRawConfig));
		}
		return contentTransformerConfig;
	}

	@Override
	public void stop() throws Exception {
		super.stop();

		if (this.plugin != null) {
			this.plugin.stop();
		}

		if (audienceRightChecker != null) {
			audienceRightChecker.unregister();
		}
        for (ENTBrokerListener listener : listeners) {
            listener.stop();
        }
	}
}
